package orrery.app.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.game.PlayerColor
import orrery.game.Seat

/** The side margin of every bar, pane and dock. */
@Composable
internal fun sideMargin(): Dp = if (LocalExpanded.current) 24.dp else 16.dp

private val Dot = 6.dp

/** Between two phases, and less between dots, which need no gap to be told apart. */
private val PhaseGap = 14.dp
private val DotGap = 8.dp

/** Between the phases and what else is said beside them. */
private val NoteGap = 16.dp

private val Marker = 3.dp

/** What a [TextAction] is wide beside its word: its icon, the gap after that, and the button's own margins. */
private val ActChrome = 52.dp

@Composable
private fun Bar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().grouped().heightIn(min = if (LocalLow.current) touchTarget() else rowHeight()),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

/** What the screen that is shown puts in the bar above it, when another has drawn that bar. */
@Stable
class BarActs {
    var acts by mutableStateOf(emptyList<MenuAct>())
        internal set

    /** Null on a screen that has no steps of its own. */
    var steps by mutableStateOf<BarStep?>(null)
        internal set
}

/** The step back of a screen that has its own, for the undo bar: [undo] names it, null when there is none. */
class BarStep(val undo: String?, val onUndo: () -> Unit)

val LocalBarActs = staticCompositionLocalOf { BarActs() }

/** Puts [acts] in the [TopBar] of the frame around this screen, for as long as the screen is there. */
@Composable
fun ActsInBar(acts: List<MenuAct>) {
    val bar = LocalBarActs.current
    SideEffect { bar.acts = acts }
    DisposableEffect(bar) { onDispose { bar.acts = emptyList() } }
}

/** Gives the undo bar of the frame around this screen its [step], for as long as the screen is there. */
@Composable
fun StepInBar(step: BarStep) {
    val bar = LocalBarActs.current
    SideEffect { bar.steps = step }
    DisposableEffect(bar) { onDispose { bar.steps = null } }
}

/**
 * With their words where there is room for a rail beside the content and [words] fit, in a menu elsewhere; but one that
 * stands alone and has an icon is not worth a menu.
 */
@Composable
private fun BarActions(actions: List<MenuAct>, words: Boolean = true) {
    if ((LocalExpanded.current && words) || actions.singleOrNull()?.icon != null) {
        actions.forEach { TextAction(it.text, it.run, icon = it.icon) }
    } else {
        Menu("More", actions)
    }
}

/** How wide [actions] are as [TextAction]s side by side, in pixels. */
@Composable
private fun TextMeasurer.width(actions: List<MenuAct>): Int {
    val style = MaterialTheme.typography.titleMedium
    return with(LocalDensity.current) { actions.sumOf { width(it.text, style) + ActChrome.roundToPx() } }
}

/**
 * Where the evening is: the [round] and its [phases], the [current] one marked. It is one thing to TalkBack, "Round 2,
 * Action phase", and nothing to tap. [note] is what else holds everywhere, such as "Paused"; it goes where even the dots
 * leave it no room.
 */
@Composable
fun StageBar(
    round: Int,
    phases: List<String>,
    current: Int,
    note: String? = null,
    actions: List<MenuAct> = emptyList(),
) = BoxWithConstraints {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val start = sideMargin()
    val end = if (LocalExpanded.current) 12.dp else 4.dp
    val least = with(LocalDensity.current) {
        dotted(measurer, "Round $round", phases, current, type) + NoteGap.roundToPx()
    }
    val noted = least + (note?.let { measurer.width(it, type.titleMedium) } ?: 0)
    val room = constraints.maxWidth - with(LocalDensity.current) { (start + end).roundToPx() }
    val fits = noted + measurer.width(actions) <= room
    Bar(Modifier.padding(start = start, end = end)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val said = note?.takeIf { noted <= constraints.maxWidth }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(NoteGap), Alignment.CenterVertically) {
                Evening("Round $round", phases, current, Modifier.weight(1f, fill = false))
                if (said != null) Text(said, maxLines = 1, style = type.titleMedium)
            }
        }
        BarActions(actions, words = fits)
    }
}

/** How wide this one line is, in pixels. */
private fun TextMeasurer.width(text: String, style: TextStyle): Int =
    measure(text, style, softWrap = false, maxLines = 1).size.width

private fun TextStyle.heavy() = copy(fontWeight = FontWeight.SemiBold)

/** How wide the round is with the current phase in its word and the others as dots, in pixels. */
private fun Density.dotted(
    measurer: TextMeasurer,
    round: String,
    phases: List<String>,
    current: Int,
    type: Typography,
): Int {
    val word = phases.getOrNull(current)?.let { measurer.width(it, type.bodyLarge.heavy()) } ?: 0
    return measurer.width(round, type.titleLarge) + PhaseGap.roundToPx() + word +
        (phases.size - 1) * (Dot.roundToPx() + DotGap.roundToPx())
}

/**
 * The round and the phases on one line. Where the measured words do not all fit, as with a large font, only the current
 * phase is written, and the others are dots, or left out where even those have no room.
 */
@Composable
private fun Evening(round: String, all: List<String>, at: Int, modifier: Modifier) {
    val now = all.getOrNull(at)?.let { ", $it phase" }.orEmpty()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = round + now }) {
        val type = MaterialTheme.typography
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val gap = with(density) { PhaseGap.roundToPx() }
        val room = constraints.maxWidth - measurer.width(round, type.titleLarge) - gap

        val dots = with(density) { dotted(measurer, round, all, at, type) } <= constraints.maxWidth
        val phases = if (dots) all else listOfNotNull(all.getOrNull(at))
        val current = if (dots) at else 0

        // Measured as heavy as the current one, so that no word moves when the phase does.
        fun words(style: TextStyle) = phases.map { measurer.width(it, style.heavy()) }

        val style = listOf(type.bodyLarge, type.bodyMedium)
            .firstOrNull { words(it).sum() + gap * (phases.size - 1) <= room }
        val written = style != null
        val widths = if (style != null) {
            words(style)
        } else {
            val dot = with(density) { Dot.roundToPx() }
            words(type.bodyLarge).mapIndexed { index, width -> if (index == current) width else dot }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(round, maxLines = 1, softWrap = false, style = type.titleLarge)
            Spacer(Modifier.width(PhaseGap))
            Phases(phases, current, widths, if (written) PhaseGap else DotGap) { phase, isCurrent ->
                val text = style ?: type.bodyLarge
                if (isCurrent) {
                    Text(phase, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, style = text.heavy())
                } else if (written) {
                    Text(
                        phase,
                        color = MaterialTheme.colorScheme.dim,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        style = text,
                    )
                } else {
                    Box(Modifier.size(Dot).background(MaterialTheme.colorScheme.dim, CircleShape))
                }
            }
        }
    }
}

/** The [phases] in slots of the given [widths] in pixels, and the line that moves to the [current] one. */
@Composable
private fun Phases(
    phases: List<String>,
    current: Int,
    widths: List<Int>,
    gap: Dp,
    phase: @Composable (name: String, isCurrent: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val step = with(density) { gap.roundToPx() }
    val start = widths.take(current.coerceAtLeast(0)).sumOf { it + step }
    val left by animateFloatAsState(start.toFloat(), tween(HANDOVER_MILLIS), label = "phase")
    val width by animateFloatAsState((widths.getOrNull(current) ?: 0).toFloat(), tween(HANDOVER_MILLIS), label = "line")
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.drawBehind {
            val line = Marker.toPx()
            drawRect(ink, Offset(left, size.height - line), Size(width, line))
        },
        Arrangement.spacedBy(gap),
        Alignment.CenterVertically,
    ) {
        phases.forEachIndexed { index, name ->
            Box(
                Modifier.width(with(density) { widths[index].toDp() }).padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) { phase(name, index == current) }
        }
    }
}

/** The top of a tool, and of every screen outside a game: the way back, the title, and in a game where it stands. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, support: String? = null, actions: List<MenuAct> = emptyList()) = Bar(
    Modifier.padding(
        start = if (onBack == null) sideMargin() else sideMargin() - 12.dp,
        end = if (LocalExpanded.current) 12.dp else 4.dp,
    ),
) {
    if (onBack != null) {
        IconAction(OrreryIcons.Back, "Back", onBack)
        Spacer(Modifier.width(4.dp))
    }
    Column(Modifier.weight(1f)) {
        Text(
            title,
            Modifier.semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        if (support != null) Text(support, style = MaterialTheme.typography.bodyMedium)
    }
    BarActions(actions)
}

/** Largest first, in sp: a long name takes the first in which it has its words whole on two lines, see [holds]. */
@Composable
private fun nameSizes(): List<Int> = when {
    LocalExpanded.current -> listOf(84, 64, 48)
    LocalLow.current -> listOf(34, 28)
    else -> listOf(56, 44, 34)
}

private val GlyphGap = 12.dp

/** For a name with a word too long for [nameSizes], as beside the ring on a small phone: smaller before broken. */
private val LastResort = listOf(28, 22, 18, 14)

/**
 * Who the screen is about, to be read from across the table: glyph and name, which move when the [seat] changes, then
 * [support] and [next], each a line of its own. [trailing] stands to the right of all three, such as the ring.
 */
@Composable
fun StageHead(
    seat: Seat,
    support: String?,
    next: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    val type = MaterialTheme.typography
    Column(Modifier.weight(1f)) {
        rememberHandover(seat).content { StageName(it) }
        val expanded = LocalExpanded.current
        val lines = @Composable {
            if (support != null) Text(support, style = type.bodyLarge)
            if (next != null) Text(next, style = if (expanded) type.headlineMedium else type.titleMedium)
        }
        // A low window has the width for both, but not the height.
        if (LocalLow.current) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { lines() } else lines()
    }
    trailing?.invoke()
}

@Composable
private fun StageName(seat: Seat) = BoxWithConstraints {
    val base = MaterialTheme.typography.displayLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    fun style(size: Int) = base.copy(fontSize = size.sp, lineHeight = (size * 1.08f).sp)

    fun glyph(size: Int): Dp = with(density) { size.sp.toDp() * 0.6f }

    fun fits(size: Int): Boolean {
        val room = constraints.maxWidth - with(density) { (glyph(size) + GlyphGap).roundToPx() }
        return room > 0 &&
            measurer.measure(seat.name, style(size), constraints = Constraints(maxWidth = room)).holds(2)
    }

    val largest = nameSizes()
    val sizes = largest + LastResort.filter { it < largest.last() }
    val size = sizes.firstOrNull(::fits) ?: sizes.last()
    Row(horizontalArrangement = Arrangement.spacedBy(GlyphGap), verticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(seat.color, Modifier.size(glyph(size)))
        Text(
            seat.name,
            Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            // A word too long for the smallest of the sizes, as with the largest text, shrinks further.
            autoSize = NameSize(size.sp).takeUnless { fits(size) },
            style = style(size).forName(),
        )
    }
}

/** What the screen is about when that is not a player, such as a step or a law. */
@Composable
fun StageTitle(title: String, support: String? = null, modifier: Modifier = Modifier, mark: PlayerColor? = null) =
    Column(modifier) {
        val type = MaterialTheme.typography
        val style = if (LocalExpanded.current) {
            type.displayMedium.copy(fontSize = 48.sp, lineHeight = 54.sp)
        } else {
            type.displaySmall.copy(fontSize = 34.sp, lineHeight = 40.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val size = with(LocalDensity.current) { style.fontSize.toDp() * 0.8f }
            if (mark != null) SeatGlyph(mark, Modifier.size(size))
            Text(
                title,
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = style,
            )
        }
        if (support != null) Text(support, style = type.bodyLarge)
    }
