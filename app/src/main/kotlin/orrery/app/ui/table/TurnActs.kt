package orrery.app.ui.table

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.EndTurnButton
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.PassButton
import orrery.app.ui.design.concerns
import orrery.app.ui.design.rememberTick
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.round.TurnId
import orrery.game.round.endTurn
import orrery.game.round.pass
import orrery.game.round.play

/**
 * The cards as equally wide tiles, each taking [share] of the row, with their [numbers] where there is room. A low
 * window has room for the names alone.
 */
@Composable
internal fun RowScope.Plays(
    cards: List<StrategyCard>,
    seat: SeatId,
    onAct: (Command) -> Unit,
    modifier: Modifier = Modifier,
    numbers: Boolean = true,
    share: Float = 1f,
) = cards.forEach { card ->
    val act = "Play ${card.name}"
    val low = LocalLow.current
    ChoiceTile(
        if (low) card.name else act,
        { onAct { play(card.id, seat) } },
        modifier.weight(share),
        number = card.initiative.takeIf { numbers && !low },
        description = act,
    )
}

/** Pass to the left of a wider End turn, as on Now; for somebody else both say the name, and need as much room. */
@Composable
internal fun RowScope.TurnEnd(
    seat: Seat,
    turn: TurnId,
    onAct: (Command) -> Unit,
    modifier: Modifier,
    style: TextStyle,
) {
    val tick = rememberTick()
    PassButton(
        seat,
        {
            tick()
            onAct { pass(seat.id, turn) }
        },
        modifier.weight(1f),
        narrow = true,
    )
    EndTurnButton(
        seat,
        {
            tick()
            onAct { endTurn(seat.id, turn) }
        },
        modifier.weight(if (concerns(seat.id)) 2f else 1f),
        style = style,
    )
}
