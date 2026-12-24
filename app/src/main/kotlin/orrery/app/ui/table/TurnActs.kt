package orrery.app.ui.table

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.EndTurnButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.rememberTick
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.round.TurnId
import orrery.game.round.endTurn
import orrery.game.round.pass
import orrery.game.round.play

/** The cards as equally wide tiles, with their [numbers] where there is room, each taking [share] of the row. */
@Composable
internal fun RowScope.Plays(
    cards: List<StrategyCard>,
    seat: SeatId,
    onAct: (Command) -> Unit,
    modifier: Modifier = Modifier,
    numbers: Boolean = true,
    share: Float = 1f,
) = cards.forEach { card ->
    ChoiceTile(
        "Play ${card.name}",
        { onAct { play(card.id, seat) } },
        modifier.weight(share),
        number = card.initiative.takeIf { numbers },
    )
}

/** Pass to the left of a wider End turn, as on Now. */
@Composable
internal fun RowScope.TurnEnd(
    seat: Seat,
    turn: TurnId,
    onAct: (Command) -> Unit,
    modifier: Modifier,
    style: TextStyle,
) {
    val tick = rememberTick()
    SecondaryButton(
        "Pass",
        {
            tick()
            onAct { pass(seat.id, turn) }
        },
        modifier.weight(1f),
    )
    EndTurnButton(
        seat,
        {
            tick()
            onAct { endTurn(seat.id, turn) }
        },
        modifier.weight(2f),
        style = style,
    )
}
