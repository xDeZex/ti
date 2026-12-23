package orrery.app.ui.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.SeatTile
import orrery.game.Seat
import orrery.game.clock.seatTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.round.play
import orrery.game.round.unplayedCards
import orrery.game.score.points
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.store.TableLook

/** For a screen that lies on the table: every seat on an edge, turned to its player. [middle] follows `look.turn`. */
@Composable
internal fun FlatView(
    state: GameState,
    now: Long,
    onAct: (Command) -> Unit,
    look: TableLook,
    undoBar: @Composable () -> Unit,
    middle: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
    val seats = state.setup.seats
    val edges = Edges.of(seats.indices.map { seats[(it + look.shift) % seats.size] }, wide = maxWidth >= maxHeight)
    val depth = if (LocalExpanded.current) 188.dp else 120.dp
    val gap = Arrangement.spacedBy(8.dp)
    val tile = @Composable { seat: Seat, turns: Int, modifier: Modifier ->
        Rotated(turns, modifier) { EdgeTile(state, seat, now, onAct) }
    }
    Column(Modifier.fillMaxSize(), gap) {
        if (edges.top.isNotEmpty()) {
            Row(Modifier.height(depth), gap) {
                edges.top.forEach { tile(it, 2, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.weight(1f), gap) {
            if (edges.left.isNotEmpty()) {
                Column(Modifier.width(depth), gap) {
                    edges.left.asReversed().forEach { tile(it, 1, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
            Rotated(look.turn, Modifier.weight(1f).fillMaxHeight()) {
                Column {
                    Middle(state, onAct, Modifier.weight(1f), middle)
                    // Outside what scrolls: undo is always in sight.
                    undoBar()
                }
            }
            if (edges.right.isNotEmpty()) {
                Column(Modifier.width(depth), gap) {
                    edges.right.forEach { tile(it, 3, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
        if (edges.bottom.isNotEmpty()) {
            Row(Modifier.height(depth), gap) {
                edges.bottom.asReversed().forEach { tile(it, 0, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** The seats along each edge, clockwise as they sit: top from the left, right from the top, bottom from the right. */
private class Edges(val top: List<Seat>, val right: List<Seat>, val bottom: List<Seat>, val left: List<Seat>) {
    companion object {
        /** The long edges take more. The short ones have one seat each, but for three seats, where one stays free. */
        fun of(seats: List<Seat>, wide: Boolean): Edges {
            val short = if (seats.size > 3) 2 else 1
            val first = (seats.size - short + 1) / 2
            val second = seats.size - short - first
            val counts = if (wide) listOf(first, 1, second, short - 1) else listOf(1, first, short - 1, second)
            var from = 0
            val (top, right, bottom, left) = counts.map { count ->
                seats.subList(from, from + count).also {
                    from +=
                        count
                }
            }
            return Edges(top, right, bottom, left)
        }
    }
}

/** The active seat ends its own turn, on its own side of the table. */
@Composable
private fun EdgeTile(state: GameState, seat: Seat, now: Long, onAct: (Command) -> Unit) {
    val type = MaterialTheme.typography
    val active = seat.id == state.activeSeat()
    val out = state.isEliminated(seat.id)
    SeatTile(
        seat,
        active,
        passed = seat.id in state.round.passed,
        Modifier.fillMaxSize(),
        detail = if (out) null else spell(state.seatTime(seat.id, now)),
        out = out,
        below = if (active) ({ EdgeButtons(state, seat, onAct) }) else null,
    ) {
        Text(
            "${state.points(seat.id)}",
            style = if (LocalExpanded.current) {
                type.displayLarge.copy(fontSize = 72.sp, lineHeight = 76.sp)
            } else {
                type.displaySmall.copy(lineHeight = 36.sp)
            },
        )
    }
}

@Composable
private fun EdgeButtons(state: GameState, seat: Seat, onAct: (Command) -> Unit) =
    Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        val expanded = LocalExpanded.current
        QuietButton("Pass", { onAct { pass(seat.id) } }, Modifier.weight(1f))
        PrimaryButton(
            when (val next = state.nextSeat()) {
                null -> "End turn"

                // A phone's tile has no room for the name; that seat lies in sight anyway.
                else -> if (expanded) "Next: ${state.nameOf(next)}" else "Next"
            },
            { onAct { endTurn(seat.id) } },
            Modifier.weight(if (expanded) 2f else 1f),
            if (expanded) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
        )
    }

@Composable
private fun Middle(
    state: GameState,
    onAct: (Command) -> Unit,
    modifier: Modifier,
    rest: @Composable ColumnScope.() -> Unit,
) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.Center) {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    val glance = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp) else type.displaySmall
    FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(48.dp)) {
        state.activeSeat()?.let {
            Text(state.nameOf(it), color = MaterialTheme.colorScheme.primary, maxLines = 1, style = glance)
        }
        Text("Round ${state.round.number}", maxLines = 1, style = glance)
    }
    FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        state.activeSeat()?.let(state::unplayedCards).orEmpty().forEach { card ->
            QuietButton("Play ${card.name}", { onAct { play(card.id) } })
        }
    }
    rest()
}
