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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.NameSize
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatTile
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.activeNameColor
import orrery.app.ui.design.forName
import orrery.app.ui.design.grouped
import orrery.app.ui.design.line
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.seatTileHeight
import orrery.app.ui.design.standing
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

/** Every control fits in one row here, above undo and redo. */
private val PinnedWidth = 324.dp

/** A tile that shares its edge with two others while the active one takes the room. */
private val NarrowTile = 170.dp

/** A middle narrower than this has a word to a line. */
private val SliverWidth = 130.dp

/** The least window with room for a middle between the seats. */
private val FlatWidth = 360.dp
private val FlatHeight = 560.dp

/**
 * Whether a window of this size can lie flat: whoever has the turn, with two cards to play and at the player's font
 * size, leaves the middle two rows to tap and the name with its line.
 */
@Composable
internal fun hasRoomToLieFlat(width: Dp, height: Dp): Boolean {
    val (name, under) = MaterialTheme.typography.run {
        if (LocalExpanded.current) {
            displayLarge to headlineSmall
        } else {
            displaySmall to
                titleLarge
        }
    }
    val middle = minOf(width, height) - resting() - acting(rows = 2) - space() * 4
    val least = max(touchTarget() * 2, name.line(0.66f) * 2 + under.line())
    // A fraction may be lost where text is counted in dp.
    return width >= FlatWidth && height >= FlatHeight && middle > least - 1.dp
}

/**
 * For a screen that lies on the table: every seat on an edge, turned to its player, [shift] seats further round. The
 * middle faces the active player, and [byHand] quarter turns further if somebody turned it. While there is something
 * else to do than to end a turn, the screen's one panel is turned to its actor the same way, see [turnsToFace]; the
 * ring takes its place while the seats are shifted, until [seated]. Then the middle faces [facing] and no tile acts.
 */
@Composable
internal fun FlatView(
    state: GameState,
    now: Long,
    timer: RunningTimer?,
    onAct: (Command) -> Unit,
    shift: Int,
    byHand: Int,
    controls: @Composable (way: Boolean, rest: Boolean, tight: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
    facing: SeatId? = state.activeSeat(),
    seated: (() -> Unit)? = null,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(space())) {
    val edges = Edges.of(state, shift, wide = maxWidth >= maxHeight)
    val gap = Arrangement.spacedBy(space())
    val acting = state.actingSeat().takeIf { seated == null }
    val tile = @Composable { seat: Seat, turns: Int, modifier: Modifier ->
        Rotated(turns, modifier) { EdgeTile(state, seat, timer, onAct.takeIf { seat.id == acting }) }
    }
    Column(Modifier.fillMaxSize(), gap) {
        if (edges.top.isNotEmpty()) {
            Row(Modifier.height(depth(state, edges.top, acting)), gap) {
                edges.top.forEach { tile(it, TOP, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.weight(1f), gap) {
            if (edges.left.isNotEmpty()) {
                Column(Modifier.width(depth(state, edges.left, acting)), gap) {
                    edges.left.asReversed().forEach { tile(it, LEFT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
            Rotated(edges.turnsTo(facing) + byHand, Modifier.weight(1f).fillMaxHeight()) {
                Middle(state, now, timer, controls, problem, undoBar, seated)
            }
            if (edges.right.isNotEmpty()) {
                Column(Modifier.width(depth(state, edges.right, acting)), gap) {
                    edges.right.forEach { tile(it, RIGHT, Modifier.weight(1f).fillMaxWidth()) }
                }
            }
        }
        if (edges.bottom.isNotEmpty()) {
            Row(Modifier.height(depth(state, edges.bottom, acting)), gap) {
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

/** One row of the active tile's acts: a touch target, or its text where a large font makes that more. */
@Composable
private fun actHeight(): Dp {
    val line = MaterialTheme.typography.titleMedium.line()
    return max(touchTarget(), line * (if (LocalExpanded.current) 2 else 1) + 16.dp)
}

/** The name and what stands under it, which grow with the font, so that a large one does not cut the buttons. */
@Composable
private fun header(active: Boolean): Dp {
    // The font needs this much more than its size, whatever line height it is given.
    val points = with(LocalDensity.current) { pointsStyle().fontSize.toDp() * 1.25f } + 12.dp
    return maxOf(touchTarget(), seatTileHeight(active), points)
}

@Composable
private fun pointsStyle(): TextStyle = MaterialTheme.typography.run {
    if (LocalExpanded.current) {
        displayLarge.copy(
            fontSize = 72.sp,
            lineHeight = 76.sp,
        )
    } else {
        displaySmall.copy(lineHeight = 36.sp)
    }
}

@Composable
private fun resting(): Dp = max(if (LocalExpanded.current) 128.dp else 68.dp, header(active = false))

/** With so many [rows] of acts under the name. */
@Composable
private fun acting(rows: Int): Dp = max(resting(), header(active = true) + actHeight() * rows + space() * rows + 8.dp)

/** How deep the tiles of an [edge] are. The active one holds its player's acts, so its edge is deeper. */
@Composable
private fun depth(state: GameState, edge: List<Seat>, acting: SeatId?): Dp {
    val active = edge.find { it.id == acting } ?: return resting()
    return acting(rows = if (state.playableCards(active.id).isEmpty()) 1 else 2)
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
private fun EdgeTile(state: GameState, seat: Seat, timer: RunningTimer?, onAct: ((Command) -> Unit)?) =
    BoxWithConstraints {
        val narrow = maxWidth < NarrowTile * LocalDensity.current.fontScale
        val active = seat.id == state.activeSeat()
        val out = state.isEliminated(seat.id)
        val passed = seat.id in state.round.passed
        val next = seat.id == state.nextSeat()
        val time = timeOf(seat.id, timer)
        SeatTile(
            seat,
            active,
            passed,
            Modifier.fillMaxSize(),
            detail = time?.takeUnless { out || (narrow && passed) },
            // Where there is no width for the word, the time alone.
            brief = time?.removePrefix(BANK),
            out = out,
            next = next,
            narrow = narrow,
            spoken = spoken(state, seat, time),
            underGlyph = { if (!out) CardNumbers(state, seat.id) },
            below = onAct?.let { { EdgeActs(state, seat, it) } },
        ) {
            Text("${state.points(seat.id)}", style = pointsStyle())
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

/** Undo stays outside what scrolls, and so do the way out and the pause where the middle is small. */
@Composable
private fun Middle(
    state: GameState,
    now: Long,
    timer: RunningTimer?,
    controls: @Composable (way: Boolean, rest: Boolean, tight: Boolean) -> Unit,
    problem: @Composable () -> Unit,
    undoBar: @Composable () -> Unit,
    seated: (() -> Unit)?,
) = BoxWithConstraints {
    val width = maxWidth
    val height = maxHeight
    val roomy = minOf(width, height) >= RoomyMiddle
    val scrolling = @Composable { modifier: Modifier ->
        Column(modifier.verticalScroll(rememberScrollState()), Arrangement.Center) {
            when {
                seated != null -> Seating(seated)
                timer == null -> Round(state, now)
                else -> TimedRound(state, now, timer, width, height)
            }
            if (roomy) controls(true, true, false)
            problem()
        }
    }
    val pinned = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (!roomy) controls(true, true, true)
            undoBar()
        }
    }
    if (!roomy && maxWidth > maxHeight) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            scrolling(Modifier.weight(1f).fillMaxHeight())
            pinned(Modifier.width(PinnedWidth * LocalDensity.current.fontScale))
        }
    } else {
        Column {
            scrolling(Modifier.weight(1f))
            pinned(Modifier)
        }
    }
}

/** What the last tap on "Seats" did, and the way back to the phase. */
@Composable
private fun Seating(done: () -> Unit) {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    Column(Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp), Arrangement.spacedBy(8.dp)) {
        Text("Everybody moved one place", style = if (expanded) type.headlineMedium else type.titleMedium)
        Text("Tap Seats until each name lies before its player.", style = type.bodyLarge)
        SecondaryButton("Done", done)
    }
}

/** Whose turn it is, in which round, and how long that round's phase has run. */
@Composable
private fun Round(state: GameState, now: Long) {
    val type = MaterialTheme.typography
    val expanded = LocalExpanded.current
    // Between the tiles of an upright phone there is no width to spare.
    val margin = Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp)
    val round = "Round ${state.round.number}"
    if (expanded) {
        val glance = type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp)
        FlowRow(margin, Arrangement.spacedBy(48.dp)) {
            ActiveName(state, glance)
            Text(round, maxLines = 1, style = glance)
        }
        Text(clockLine(state, now), margin, style = type.headlineSmall)
        Next(state, margin)
    } else {
        // Nor height: there the tile of whoever is next is close enough.
        Column(margin) {
            ActiveName(state, type.displaySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(round, Modifier.alignByBaseline(), maxLines = 1, style = type.titleLarge)
                Text(clockLine(state, now), Modifier.alignByBaseline(), style = type.titleMedium)
            }
        }
    }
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
    val size = minOf(width / if (wide) 5 else 3, height * 0.36f).coerceIn(
        if (expanded) {
            96.dp
        } else if (wide) {
            44.dp
        } else {
            36.dp
        },
        160.dp,
    )
    val line = if (expanded) type.headlineSmall else type.titleMedium
    Column(Modifier.padding(horizontal = if (expanded) 16.dp else 4.dp)) {
        if (wide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (expanded) 48.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f, fill = false)) { ActiveName(state, glance) }
                TurnDigits(timer, size)
            }
        } else {
            ActiveName(state, glance)
            TurnDigits(timer, size)
        }
        TurnLine(timer)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(if (expanded) 32.dp else 16.dp)) {
            // A phone may have no height for a second line, and the tile says the bank as well: but not that it runs.
            val roomy = expanded || (!wide && width >= SliverWidth)
            val fromBank = timer.countdown?.let(timer.game::standing)?.startsWith(BANK) == false
            if (roomy || fromBank) TurnStanding(timer, line)
            if (roomy || !fromBank) Text("Round ${state.round.number} · ${clockLine(state, now)}", style = line)
            if (expanded) Next(state)
        }
    }
}

/** The active player, who moves with the turn; in a sliver a word to a line, under the glyph. */
@Composable
private fun ActiveName(state: GameState, style: TextStyle) {
    val expanded = LocalExpanded.current
    rememberHandover(state.activeSeat()).content { id ->
        val seat = id?.let(state::seat) ?: return@content
        BoxWithConstraints {
            val sliver = maxWidth < SliverWidth
            val name = @Composable {
                Text(
                    seat.name,
                    Modifier.turnOf(seat),
                    autoSize = if (sliver) {
                        NameSize(style.fontSize, single = 1f, stacked = 1f, least = 0.36f, lines = 4)
                    } else {
                        NameSize(style.fontSize)
                    },
                    color = activeNameColor(),
                    maxLines = if (sliver) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    style = style.forName(),
                )
            }
            val glyph = @Composable { SeatGlyph(seat.color, Modifier.size(if (expanded) 48.dp else 24.dp)) }
            if (sliver) {
                Column {
                    glyph()
                    name()
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    glyph()
                    name()
                }
            }
        }
    }
}
