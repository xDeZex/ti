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
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Window
import orrery.catalog.Ruleset
import orrery.game.event.GameEvent
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise

/** An act held back, with the game and the screen it was asked for on. */
private class Waiting(val command: Command, val advice: List<Advice>, val game: GameState, val screen: Screen)

/**
 * Gives [content] the way to act in a game. An act that [advice] speaks against waits under a sheet for "Anyway" or
 * "Cancel"; a change of the game or of [screen] drops it, because it was meant for what was there before. [content] is
 * also told through [LocalReadOnly] that the game takes no acts.
 */
@Composable
fun AdviceGate(
    session: GameSession,
    screen: Screen,
    advice: (GameState, Ruleset, List<GameEvent>) -> List<Advice> = ::advise,
    content: @Composable (act: (Command) -> Unit) -> Unit,
) {
    var waiting by remember { mutableStateOf<Waiting?>(null) }
    val drawn by session.state.collectAsState()
    val shown = waiting?.takeIf { it.game === drawn?.game && it.screen == screen }
    SideEffect {
        // Against the session's own game: the one drawn can lag behind a tap, and would drop an act just held.
        val held = waiting
        if (held != null && (held.game !== session.state.value?.game || held.screen != screen)) waiting = null
    }

    val act: (Command) -> Unit = act@{ command ->
        val now = session.state.value ?: return@act
        val against = if (now.readOnly) emptyList() else advice(now.game, now.ruleset, now.game.command())
        if (against.isEmpty()) session.perform(command) else waiting = Waiting(command, against, now.game, screen)
    }

    // The sheet stands outside the frame of the game, and its buttons are a tablet's on a tablet too.
    Window {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalReadOnly provides (drawn?.readOnly == true)) { content(act) }
            // After the content, so that back closes the sheet and not the screen under it.
            BackHandler(enabled = shown != null) { waiting = null }
            if (shown != null) {
                AdviceSheet(
                    shown.advice,
                    onAnyway = {
                        // Taken before it is done, so that a second tap finds nothing.
                        val held = waiting
                        waiting = null
                        if (held != null && held.game === session.state.value?.game) session.perform(held.command)
                    },
                    onCancel = { waiting = null },
                    Modifier.padding(16.dp).widthIn(max = 560.dp),
                )
            }
        }
    }
}
