package orrery.app.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatTile
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.touchTarget
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.nextSeat
import orrery.game.round.playableCards
import orrery.game.round.turnId
import orrery.game.score.points
import orrery.game.setup.isEliminated
import orrery.game.setup.seat

/** Below this, either way, the middle cannot show everything at once. */
private val RoomyMiddle = 320.dp

/** The controls of the way out fit in one row here, and undo beside redo. */
private val PinnedWidth = 296.dp

/**
 * For a screen that lies on the table: every seat on an edge, turned to its player, [shift] seats further round. The
 * middle faces the active player, and [byHand] quarter turns further if somebody turned it. While there is something
 * else to do than to end a turn, the screen's one panel is turned to its actor the same way, see [turnsToFace].
 */
@Composable
internal fun FlatView(
    state: GameState,
    now: Long,
    timer: RunningTimer?,
    onAct: (Command) -> Unit,
    shift: Int,
    byHand: Int,
    controls: @Composable (way: Boolean, rest: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(space())) {
    val edges = Edges.of(state, shift, wide = maxWidth >= maxHeight)
    val gap = Arrangement.spacedBy(space())
    val tile = @Composable { seat: Seat, turns: Int, modifier: Modifier ->
        Rotated(turns, modifier) { EdgeTile(state, seat, now, timer, onAct) }
    }
    Column(Modifier.fillMaxSize(), gap) {
        if (edges.top.isNotEmpty()) {
            Row(Modifier.height(depth(state, edges.top)), gap) {
                edges.top.forEach { tile(it, TOP, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.weight(1f), gap) {
            if (edges.left.isNotEmpty()) {
                Column(Modifier.width(depth(state, edges.left)), gap) {
                    edges.left.asReversed().forEach { tile(it, LEFT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
            Rotated(edges.turnsTo(state.activeSeat()) + byHand, Modifier.weight(1f).fillMaxHeight()) {
                Middle(state, now, timer, controls, problem, undoBar)
            }
            if (edges.right.isNotEmpty()) {
                Column(Modifier.width(depth(state, edges.right)), gap) {
                    edges.right.forEach { tile(it, RIGHT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
        if (edges.bottom.isNotEmpty()) {
            Row(Modifier.height(depth(state, edges.bottom)), gap) {
                edges.bottom.asReversed().forEach { tile(it, BOTTOM, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** The quarter turns that face [seat] where it sits round a screen that lies flat, [shift] seats further round. */
internal fun turnsToFace(state: GameState, seat: SeatId?, shift: Int, wide: Boolean): Int =
    Edges.of(state, shift, wide).turnsTo(seat)

/** Between the tiles and around them; a phone needs the room. */
@Composable
private fun space(): Dp = if (LocalExpanded.current) 8.dp else 4.dp

/** What [text] high comes to at the player's font size. */
@Composable
private fun textHeight(expanded: Int, compact: Int): Dp =
    with(LocalDensity.current) { (if (LocalExpanded.current) expanded else compact).sp.toDp() }

/** One row of the active tile's acts: a touch target, or two lines of text where a large font makes that more. */
@Composable
private fun actHeight(): Dp = max(touchTarget(), textHeight(expanded = 48, compact = 32) + 16.dp)

/**
 * How deep the tiles of an [edge] are. The active one holds its player's acts under the name, so its edge is deeper.
 * What is text grows with the font, so that a large one does not cut the buttons.
 */
@Composable
private fun depth(state: GameState, edge: List<Seat>): Dp {
    val header = max(touchTarget(), textHeight(expanded = 88, compact = 52) + 16.dp)
    val resting = max(if (LocalExpanded.current) 188.dp else 72.dp, header)
    val active = edge.find { it.id == state.actingSeat() } ?: return resting
    val rows = if (state.playableCards(active.id).isEmpty()) 1 else 2
    return max(resting, header + actHeight() * rows + space() * rows + 8.dp)
}

/** The seat whose tile holds its turn's acts: the active one, but none in a game that drops them. */
@Composable
private fun GameState.actingSeat(): SeatId? = activeSeat().takeUnless { LocalReadOnly.current }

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
        fun of(state: GameState, shift: Int, wide: Boolean): Edges {
            val seated = state.setup.seats
            val seats = seated.indices.map { seated[(it + shift) % seated.size] }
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

/** The active seat does all of its turn on its own side of the table; the one after it reads there that it is next. */
@Composable
private fun EdgeTile(state: GameState, seat: Seat, now: Long, timer: RunningTimer?, onAct: (Command) -> Unit) {
    val type = MaterialTheme.typography
    val active = seat.id == state.activeSeat()
    val out = state.isEliminated(seat.id)
    SeatTile(
        seat,
        active,
        passed = seat.id in state.round.passed,
        Modifier.fillMaxSize(),
        detail = if (out) null else timeOf(state, seat.id, now, timer),
        out = out,
        next = seat.id == state.nextSeat(),
        below = if (seat.id == state.actingSeat()) ({ EdgeActs(state, seat, onAct) }) else null,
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
private fun EdgeActs(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    val gap = Arrangement.spacedBy(space())
    val row = Modifier.fillMaxWidth().height(actHeight())
    val side = if (expanded) 12.dp else 8.dp
    // A dock of its own: on the tile's ground a card to play could not be told from a text.
    val dock = Modifier.grouped().background(MaterialTheme.colorScheme.surfaceContainerLow)
    Column(dock.padding(start = side, end = side, top = space(), bottom = 8.dp), gap) {
        val cards = state.playableCards(seat.id)
        val turn = state.turnId()
        if (cards.isNotEmpty()) {
            Row(row, gap) {
                Plays(cards, seat.id, onAct, Modifier.fillMaxHeight(), numbers = expanded)
            }
        }
        Row(row, gap) {
            TurnEnd(seat, turn, onAct, Modifier.fillMaxHeight(), if (expanded) type.headlineSmall else type.titleMedium)
        }
    }
}

/** Undo stays outside what scrolls, and so does the way out where the middle is small. */
@Composable
private fun Middle(
    state: GameState,
    now: Long,
    timer: RunningTimer?,
    controls: @Composable (way: Boolean, rest: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
) = BoxWithConstraints {
    val width = maxWidth
    val height = maxHeight
    val roomy = minOf(width, height) >= RoomyMiddle
    val scrolling = @Composable { modifier: Modifier ->
        Column(modifier.verticalScroll(rememberScrollState()), Arrangement.Center) {
            if (timer == null) Round(state, now) else TimedRound(state, now, timer, width, height)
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

/** Whose turn it is, in which round, and how long the phase has run. */
@Composable
private fun Round(state: GameState, now: Long) {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    val glance = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp) else type.displaySmall
    // Between the tiles of an upright phone there is no width to spare.
    val margin = Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp)
    FlowRow(margin, Arrangement.spacedBy(48.dp)) {
        ActiveName(state, glance, shrinks = true)
        Text("Round ${state.round.number}", maxLines = 1, style = glance)
    }
    Text(clockLine(state, now), margin, style = if (expanded) type.headlineSmall else type.titleMedium)
    // A phone has no height for it, and there the tile of whoever is next is close enough.
    if (expanded) Next(state, margin)
}

/**
 * [Round] on the clock: the countdown is the largest thing here, beside the name in a middle [width] by [height] that
 * is wide, and under it in a tall one.
 */
@Composable
private fun TimedRound(state: GameState, now: Long, timer: RunningTimer, width: Dp, height: Dp) {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    val glance = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp) else type.displaySmall
    val wide = width > height
    val size = minOf(width / if (wide) 5 else 3, height * 0.36f).coerceIn(if (expanded) 96.dp else 44.dp, 160.dp)
    val line = if (expanded) type.headlineSmall else type.titleMedium
    Column(Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp)) {
        if (wide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (expanded) 48.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f, fill = false)) { ActiveName(state, glance, shrinks = true) }
                TurnDigits(timer, size)
            }
        } else {
            ActiveName(state, glance, shrinks = true)
            TurnDigits(timer, size)
        }
        TurnLine(timer)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(if (expanded) 32.dp else 16.dp)) {
            TurnStanding(timer, line)
            Text("Round ${state.round.number} · ${clockLine(state, now)}", style = line)
            if (expanded) Next(state)
        }
    }
}

/** The active player, who moves with the turn. One that [shrinks] does so rather than being cut. */
@Composable
private fun ActiveName(state: GameState, style: TextStyle, shrinks: Boolean = false) {
    val expanded = LocalExpanded.current
    rememberHandover(state.activeSeat()).content { seat ->
        seat?.let(state::seat)?.let {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SeatGlyph(it.color, Modifier.size(if (expanded) 48.dp else 24.dp))
                Text(
                    it.name,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    autoSize = if (shrinks) {
                        TextAutoSize.StepBased(
                            style.fontSize * 0.6f,
                            style.fontSize,
                            1.sp,
                        )
                    } else {
                        null
                    },
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = style,
                )
            }
        }
    }
}
