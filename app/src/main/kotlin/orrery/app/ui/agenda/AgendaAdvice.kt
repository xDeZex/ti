package orrery.app.ui.agenda

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import orrery.app.ui.design.AdviceSheet
import orrery.app.ui.design.HeldAct
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.LocalTable
import orrery.app.ui.design.Table
import orrery.app.wakesOnTouch
import orrery.game.log.Command
import orrery.game.log.GameState

/**
 * Gives the sheet in [content] its way to act. The app's own advice lies in the window of the screen, so under a sheet
 * and out of reach. Here an act is weighed first, and the advice against it stands in a window above the sheet, which
 * stays as it was filled in until [onAnyway] or a way back. The act waits as [HeldAct] has it.
 */
@Composable
internal fun Advised(
    state: GameState,
    onAct: (Command) -> Unit,
    onAnyway: (Command) -> Unit,
    content: @Composable (act: (Command) -> Unit) -> Unit,
) {
    val waiting = remember { HeldAct() }
    val drawn by rememberUpdatedState(state)
    val table = LocalTable.current ?: remember { Table({ drawn }, { false }, {}) }
    // As at the gate, a game that drops the act has nothing to say against it.
    val readOnly = LocalReadOnly.current
    SideEffect { waiting.follow(table) }
    DisposableEffect(table) { onDispose { waiting.abandon(table) } }
    content { command ->
        if (readOnly || !waiting.hold(command, table.game() ?: state)) onAct(command)
    }
    waiting.held?.let { held ->
        Dialog(waiting::drop, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            AdviceSheet(
                held.advice,
                onAnyway = { waiting.take(table)?.let(onAnyway) },
                onCancel = waiting::drop,
                Modifier.wakesOnTouch().padding(16.dp).widthIn(max = 560.dp),
            )
        }
    }
}
