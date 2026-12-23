package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PinnedPane
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.round.play
import orrery.game.round.startStatusPhase
import orrery.game.round.unplayedCards
import orrery.game.setup.nameOf

/** Whose turn it is, or, while a strategy card is being played, who still has to answer it. */
@Composable
internal fun ActionPanel(state: GameState, onAct: (Command) -> Unit, onScore: (() -> Unit)?) {
    val action = state.round.strategicAction
    if (action == null) TurnPanel(state, onAct) else SecondariesPanel(state, action, onAct, onScore)
}

@Composable
private fun TurnPanel(state: GameState, onAct: (Command) -> Unit) = PinnedPane({ TurnButtons(state, onAct) }) {
    val active = state.activeSeat()
    Headline(
        state,
        above = "Round ${state.round.number} · Action",
        title = if (active == null) "Everyone has passed" else state.nameOf(active),
        below = active?.let { state.nextSeat()?.let { "Next: ${state.nameOf(it)}" } ?: "Last player" },
        seat = active,
    )
    SeatOrder(state)
}

@Composable
private fun ColumnScope.TurnButtons(state: GameState, onAct: (Command) -> Unit) {
    val active = state.activeSeat()
    if (active == null) {
        PrimaryButton("Status phase", { onAct { startStatusPhase() } }, Modifier.fillMaxWidth())
        return
    }
    val unplayed = state.unplayedCards(active)
    if (unplayed.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            unplayed.forEach { card ->
                QuietButton("Play ${card.name}", { onAct { play(card.id) } }, Modifier.weight(1f))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietButton("Pass", { onAct { pass(active) } }, Modifier.weight(1f))
        PrimaryButton("End turn", { onAct { endTurn(active) } }, Modifier.weight(2f))
    }
}
