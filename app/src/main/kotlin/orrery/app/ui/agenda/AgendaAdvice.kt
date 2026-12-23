package orrery.app.ui.agenda

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import orrery.app.ui.design.AdviceSheet
import orrery.app.ui.design.LocalReadOnly
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise

/**
 * Gives the sheet in [content] its way to act. The app's own advice lies in the window of the screen, so under a sheet
 * and out of reach. Here an act is weighed first, and the advice against it stands in a window above the sheet, which
 * stays as it was filled in until [onAnyway] or a way back.
 */
@Composable
internal fun Advised(
    state: GameState,
    onAct: (Command) -> Unit,
    onAnyway: (Command) -> Unit,
    content: @Composable (act: (Command) -> Unit) -> Unit,
) {
    var held by remember(state) { mutableStateOf<Pair<Command, List<Advice>>?>(null) }
    // As at the gate, a game that drops the act has nothing to say against it.
    val readOnly = LocalReadOnly.current
    content { command ->
        val against = if (readOnly) emptyList() else advise(state, state.setup.ruleset, state.command())
        if (against.isEmpty()) onAct(command) else held = command to against
    }
    held?.let { (command, advice) ->
        val cancel = { held = null }
        Dialog(cancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            AdviceSheet(
                advice,
                onAnyway = {
                    // Taken before it is done, so that a second tap finds nothing.
                    if (held != null) {
                        held = null
                        onAnyway(command)
                    }
                },
                onCancel = cancel,
                Modifier.padding(16.dp).widthIn(max = 560.dp),
            )
        }
    }
}
