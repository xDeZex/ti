package orrery.app.ui.now

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.EndTurnButton
import orrery.app.ui.design.InitiativeRing
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.PassButton
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.rememberTick
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.cardsOf
import orrery.game.round.endTurn
import orrery.game.round.initiativeOrder
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.round.play
import orrery.game.round.playableCards
import orrery.game.round.startStatusPhase
import orrery.game.round.turnId
import orrery.game.setup.factionName
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/**
 * Whose turn it is, or, while a strategy card is being played, who still has to answer it. [beside] says that the
 * seats stand in the side pane; [busy] that the turn is just moving on.
 */
@Composable
internal fun ActionPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    onScore: () -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    onAttack: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) {
    val action = state.round.strategicAction
    val active = state.activeSeat()?.let(state::seat)
    when {
        action != null -> SecondariesPanel(state, action, onAct, onScore, busy)
        active != null -> TurnPanel(state, active, onAct, onPlayer, onAttack, beside, busy)
        else -> PassedPanel(state, onAct, onPlayer, beside, busy)
    }
}

@Composable
private fun TurnPanel(
    state: GameState,
    active: Seat,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    onAttack: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) {
    // On its side a phone's height goes to the seats, which are in turn order without a title.
    val low = LocalLow.current
    ActionPane(
        dock = { TurnDock(state, active, onAct) },
        hint = state.resolved(active.id),
        busy = busy,
        head = {
            StageHead(
                active,
                support = state.factionName(active.id),
                next = state.nextSeat()?.let { "Next: ${state.nameOf(it)}" } ?: "Last player",
                trailing = if (!beside && !low) ({ Ring(state, Modifier.size(96.dp)) }) else null,
            )
        },
        scrolls = !beside,
    ) {
        when {
            beside -> LargeRing(state)
            low -> SeatOrder(state, onPlayer, onAttack, title = null)
            else -> SeatOrder(state, onPlayer, onAttack)
        }
    }
}

@Composable
private fun DockScope.TurnDock(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val active = seat.id
    val tick = rememberTick()
    val turn = state.turnId()
    val playable = state.playableCards(active)
    if (playable.isNotEmpty()) {
        Tiles {
            playable.forEach { card ->
                ChoiceTile(
                    "Play ${card.name}",
                    { onAct { play(card.id, active) } },
                    Modifier.weight(1f),
                    number = card.initiative,
                )
            }
        }
    }
    Acts(
        secondary = {
            PassButton(
                seat,
                {
                    tick()
                    onAct { pass(active, turn) }
                },
                Modifier.fillMaxWidth(),
            )
        },
        primary = {
            EndTurnButton(
                seat,
                {
                    tick()
                    onAct { endTurn(active, turn) }
                },
                Modifier.fillMaxWidth(),
            )
        },
    )
}

/** What is left to do after a strategy card. Its name only where it is certain which one it was. */
private fun GameState.resolved(seat: SeatId): String? {
    if (!round.playedThisTurn) return null
    val card = cardsOf(seat).filter { it.id in round.played }.singleOrNull()
    return (if (card == null) "Strategy card resolved." else "${card.name} is resolved.") + " End the turn."
}

/** Only a correction leads here; the last pass itself goes on to the status phase. */
@Composable
private fun PassedPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) = ActionPane(
    dock = {
        Acts(null) { PrimaryButton("Status phase", { onAct { startStatusPhase() } }, Modifier.fillMaxWidth()) }
    },
    busy = busy,
    scrolls = !beside,
) {
    StageTitle("Everyone has passed")
    if (beside) LargeRing(state) else SeatOrder(state, onPlayer)
}

/** As large as what the name leaves of the height, so that a long one does not push it under the dock. */
@Composable
private fun ColumnScope.LargeRing(state: GameState) =
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Ring(state, Modifier.sizeIn(maxWidth = 280.dp, maxHeight = 280.dp).aspectRatio(1f))
    }

@Composable
private fun Ring(state: GameState, modifier: Modifier) = InitiativeRing(
    order = state.initiativeOrder().mapNotNull(state::seat),
    active = state.activeSeat(),
    next = state.nextSeat(),
    passed = state.round.passed,
    modifier = modifier,
)
