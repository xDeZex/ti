package orrery.app.ui.table

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.rememberTick
import orrery.catalog.StrategyCard
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.endTurn
import orrery.game.round.pass
import orrery.game.round.play
import orrery.game.round.unplayedCards

/** The cards [seat] can play now: one strategic action a turn. */
internal fun GameState.playable(seat: SeatId): List<StrategyCard> =
    if (round.playedThisTurn) emptyList() else unplayedCards(seat)

/** The cards as equally wide tiles, with their [numbers] where there is room. */
@Composable
internal fun RowScope.Plays(
    cards: List<StrategyCard>,
    onAct: (Command) -> Unit,
    modifier: Modifier = Modifier,
    numbers: Boolean = true,
) = cards.forEach { card ->
    ChoiceTile(
        "Play ${card.name}",
        { onAct { play(card.id) } },
        modifier.weight(1f),
        number = card.initiative.takeIf { numbers },
    )
}

/** Pass to the left of a wider End turn, as on Now. */
@Composable
internal fun RowScope.TurnEnd(seat: SeatId, onAct: (Command) -> Unit, modifier: Modifier, style: TextStyle) {
    val tick = rememberTick()
    SecondaryButton(
        "Pass",
        {
            tick()
            onAct { pass(seat) }
        },
        modifier.weight(1f),
    )
    PrimaryButton(
        "End turn",
        {
            tick()
            onAct { endTurn(seat) }
        },
        modifier.weight(2f),
        style = style,
    )
}
