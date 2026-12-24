package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.AdviceSheet
import orrery.app.ui.design.Facing
import orrery.app.ui.design.HeldAct
import orrery.app.ui.design.LocalFacing
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.LocalTable
import orrery.app.ui.design.Table
import orrery.app.ui.design.TurnedTo
import orrery.app.ui.design.Window
import orrery.game.event.GameEvent
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise

/**
 * Gives [content] the way to act in a game. An act that [advice] speaks against waits under a sheet for "Anyway" or
 * "Cancel", as [HeldAct] has it; a change of [screen] drops it, because it was meant for what was there before.
 * [content] is also told through [LocalReadOnly] that the game takes no acts, and through [LocalTable] how to hold
 * an act back under a sheet of its own.
 */
@Composable
fun AdviceGate(
    session: GameSession,
    screen: Screen,
    advice: (GameState, List<GameEvent>) -> List<Advice> = ::advise,
    content: @Composable (act: (Command) -> Unit) -> Unit,
) {
    val waiting = remember { HeldAct(advice) }
    var askedOn by remember { mutableStateOf(screen) }
    val table = remember(session) {
        Table(
            game = { session.state.value?.takeUnless { it.readOnly }?.game },
            others = { session.shared != null },
            tell = session::tell,
        )
    }
    val drawn by session.state.collectAsState()
    val facing = remember { Facing() }
    // While others act it stays in sight for the moment it takes to work it out again.
    val shown = waiting.held?.takeIf { askedOn == screen && (it.game === drawn?.game || table.others()) }
    SideEffect {
        // Against the session's own game: the one drawn can lag behind a tap, and would drop an act just held.
        if (askedOn == screen) waiting.follow(table) else waiting.drop()
    }

    val act: (Command) -> Unit = act@{ command ->
        val now = session.state.value ?: return@act
        askedOn = screen
        if (now.readOnly || !waiting.hold(command, now.game)) session.perform(command)
    }

    // The sheet stands outside the frame of the game, and its buttons are a tablet's on a tablet too.
    Window {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalReadOnly provides (drawn?.readOnly == true),
                LocalTable provides table,
                LocalFacing provides facing,
            ) { content(act) }
            if (shown != null) {
                // Put up with the sheet: of two handlers the later one has back, and a ledger opened first has its own.
                BackHandler { waiting.drop() }
                TurnedTo(facing.quarterTurns) {
                    AdviceSheet(
                        shown.advice,
                        onAnyway = { waiting.take(table)?.let(session::perform) },
                        onCancel = waiting::drop,
                        Modifier.padding(16.dp).widthIn(max = 560.dp),
                    )
                }
            }
        }
    }
}
