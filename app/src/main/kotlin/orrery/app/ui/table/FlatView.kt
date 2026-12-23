package orrery.app.ui.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.SeatTile
import orrery.game.Seat
import orrery.game.SeatId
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

/** Below this, either way, the middle cannot show everything at once. */
private val RoomyMiddle = 320.dp

/** The controls of the way out fit in one row here, and undo beside redo. */
private val PinnedWidth = 296.dp

/**
 * For a screen that lies on the table: every seat on an edge, turned to its player, [shift] seats further round. The
 * middle faces the active player, and [byHand] quarter turns further if somebody turned it.
 */
@Composable
internal fun FlatView(
    state: GameState,
    now: Long,
    onAct: (Command) -> Unit,
    shift: Int,
    byHand: Int,
    controls: @Composable (way: Boolean, rest: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
    val seats = state.setup.seats
    val edges = Edges.of(seats.indices.map { seats[(it + shift) % seats.size] }, wide = maxWidth >= maxHeight)
    val depth = if (LocalExpanded.current) 188.dp else 120.dp
    val gap = Arrangement.spacedBy(8.dp)
    val tile = @Composable { seat: Seat, turns: Int, modifier: Modifier ->
        Rotated(turns, modifier) { EdgeTile(state, seat, now, onAct) }
    }
    Column(Modifier.fillMaxSize(), gap) {
        if (edges.top.isNotEmpty()) {
            Row(Modifier.height(depth), gap) {
                edges.top.forEach { tile(it, TOP, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.weight(1f), gap) {
            if (edges.left.isNotEmpty()) {
                Column(Modifier.width(depth), gap) {
                    edges.left.asReversed().forEach { tile(it, LEFT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
            Rotated(edges.turnsTo(state.activeSeat()) + byHand, Modifier.weight(1f).fillMaxHeight()) {
                Middle(state, onAct, controls, problem, undoBar)
            }
            if (edges.right.isNotEmpty()) {
                Column(Modifier.width(depth), gap) {
                    edges.right.forEach { tile(it, RIGHT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
        if (edges.bottom.isNotEmpty()) {
            Row(Modifier.height(depth), gap) {
                edges.bottom.asReversed().forEach { tile(it, BOTTOM, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** The quarter turns, clockwise, that face each edge. */
private const val BOTTOM = 0
private const val LEFT = 1
private const val TOP = 2
private const val RIGHT = 3

/** The seats along each edge, clockwise as they sit: top from the left, right from the top, bottom from the right. */
private class Edges(val top: List<Seat>, val right: List<Seat>, val bottom: List<Seat>, val left: List<Seat>) {
    /** The turns that face [seat]; with nobody to face, the bottom. */
    fun turnsTo(seat: SeatId?): Int = when {
        top.any { it.id == seat } -> TOP
        right.any { it.id == seat } -> RIGHT
        left.any { it.id == seat } -> LEFT
        else -> BOTTOM
    }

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

/** Undo stays outside what scrolls, and so does the way out where the middle is small. */
@Composable
private fun Middle(
    state: GameState,
    onAct: (Command) -> Unit,
    controls: @Composable (way: Boolean, rest: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
) = BoxWithConstraints {
    val roomy = minOf(maxWidth, maxHeight) >= RoomyMiddle
    val scrolling = @Composable { modifier: Modifier ->
        Round(state, onAct, modifier) {
            controls(roomy, true)
            problem()
        }
    }
    val pinned = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (!roomy) controls(true, false)
            undoBar()
        }
    }
    if (!roomy && maxWidth > maxHeight) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            scrolling(Modifier.weight(1f).fillMaxHeight())
            pinned(Modifier.width(PinnedWidth))
        }
    } else {
        Column {
            scrolling(Modifier.weight(1f))
            pinned(Modifier)
        }
    }
}

/** Whose turn it is in which round, and the cards still to play. */
@Composable
private fun Round(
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
            Text(
                state.nameOf(it),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = glance,
            )
        }
        Text("Round ${state.round.number}", maxLines = 1, style = glance)
    }
    // Between the tiles of an upright phone the longest card name just fits.
    FlowRow(Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp), Arrangement.spacedBy(8.dp)) {
        state.activeSeat()?.let(state::unplayedCards).orEmpty().forEach { card ->
            val padding = if (expanded) ButtonDefaults.ContentPadding else PaddingValues(12.dp)
            QuietButton("Play ${card.name}", { onAct { play(card.id) } }, padding = padding)
        }
    }
    rest()
}
