package orrery.app.ui.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import orrery.game.Seat
import orrery.game.SeatId

private fun Modifier.described(description: String?): Modifier =
    if (description == null) this else semantics { contentDescription = description }

/** What is chosen is also written heavier, for those who do not see the outline. */
@Composable
private fun chipText(chosen: Boolean): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium)

/**
 * A name in a tile or a chip: rather a second line than much smaller, and smaller rather than a word broken. See
 * [NameSize].
 */
@Composable
internal fun WholeName(text: String, style: TextStyle, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    autoSize = NameSize(style.fontSize, stacked = 1f, single = 0.85f),
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    style = style.forName(),
)

/** How many tiles of cards or players stand side by side: with large text one, or their words would not be whole. */
@Composable
fun tilesPerRow(): Int = if (isTextLarge()) 1 else 2

/**
 * One of several game things to take or play. A card that somebody took has that [seat] on it, with its glyph; when it
 * cannot be taken any more it is sunk into the ground, but still reads. Holding it asks what it is ([onHold]), which
 * never takes it and works also where it takes no tap.
 */
@Composable
fun ChoiceTile(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    number: Int? = null,
    support: String? = null,
    seat: Seat? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    description: String? = null,
    onHold: Hold? = null,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val taken = seat != null && !enabled
    val faint = Modifier.alpha(
        when {
            enabled -> 1f
            taken -> DIM
            else -> FAINT
        },
    )
    Row(
        modifier
            .heightIn(min = rowHeight())
            .tile(
                selected,
                ground = when {
                    taken -> colors.background
                    onClick == null -> colors.surfaceContainerLow
                    else -> colors.surfaceContainer
                },
                line = itemLine().takeIf { !taken && onClick != null },
            )
            .taps(onClick, enabled, onHold)
            .semantics { if (selected) this.selected = true }
            .described(description)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (number != null) Text("$number", faint, style = type.headlineMedium)
        Column(Modifier.weight(1f)) {
            WholeName(title, type.titleMedium, faint)
            if (support != null) Text(support, faint, style = type.bodyMedium)
            if (seat != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeatGlyph(seat.color, Modifier.size(18.dp))
                    WholeName(seat.name, type.bodyMedium)
                }
            }
        }
    }
}

/** What holding a thing does, and what TalkBack calls that. */
class Hold(val label: String, val run: () -> Unit)

/** A tap and a hold of one thing; a hold also where there is no tap to be had. */
private fun Modifier.taps(onClick: (() -> Unit)?, enabled: Boolean, onHold: Hold?): Modifier = when {
    onClick != null && enabled && onHold != null -> combinedClickable(
        role = Role.Button,
        onLongClickLabel = onHold.label,
        onLongClick = onHold.run,
        onClick = onClick,
    )

    else -> {
        val tap = if (onClick == null) {
            Modifier.semantics(mergeDescendants = true) {}
        } else {
            Modifier.clickable(enabled, role = Role.Button, onClick = onClick)
        }
        then(if (onHold == null) tap else tap.heldOnly(onHold))
    }
}

/** A clickable that is off takes no touch, so this one sees the hold. */
private fun Modifier.heldOnly(hold: Hold): Modifier = this
    .semantics {
        onLongClick(hold.label) {
            hold.run()
            true
        }
    }
    .pointerInput(hold) { detectTapGestures(onLongPress = { hold.run() }) }

/** The ground, the outline and the tick that every chip has. */
@Composable
private fun Chip(
    text: String,
    chosen: Boolean,
    onClick: (() -> Unit)?,
    enabled: Boolean = true,
    hint: String? = null,
    description: String? = null,
    leading: (@Composable () -> Unit)? = null,
) = Row(
    Modifier
        // As wide as it needs, also in a row that scrolls: that gives a weight no width to share out.
        .width(IntrinsicSize.Max)
        .tappable()
        .then(
            if (onClick == null) {
                Modifier
                    .tile(chosen, ground = MaterialTheme.colorScheme.surfaceContainerLow, line = null)
                    .semantics(mergeDescendants = true) { selected = chosen }
            } else {
                Modifier.tile(chosen).selectable(chosen, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            },
        )
        .described(description)
        // What only informs is read, whether or not it could be chosen.
        .alpha(if (enabled || onClick == null) 1f else FAINT)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    leading?.invoke()
    val said = @Composable { if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium) }
    if (hint != null && isTextLarge()) {
        // Under the name, which then has the whole width.
        Column(Modifier.weight(1f, fill = false)) {
            WholeName(text, chipText(chosen))
            said()
        }
    } else {
        WholeName(text, chipText(chosen), Modifier.weight(1f, fill = false))
        said()
    }
    if (chosen) Icon(OrreryIcons.Tick, contentDescription = null, Modifier.size(18.dp))
}

/**
 * Whether [name] has its words whole on two lines of [width] pixels in [style]; a hyphenated one may break after its
 * hyphen.
 */
fun TextMeasurer.holdsName(name: String, style: TextStyle, width: Int): Boolean = width > 0 &&
    name.split(Breaks).all { measure(it, style, softWrap = false).size.width <= width } &&
    measure(name, style, constraints = Constraints(maxWidth = width)).lineCount <= 2

private val Breaks = Regex(" |(?<=-)")

/** One or more players to choose, always glyph and name. [hint] is what to know before the tap, such as "3/4". */
@Composable
fun SeatChips(
    seats: List<Seat>,
    onChoose: ((Seat) -> Unit)?,
    modifier: Modifier = Modifier,
    chosen: Set<SeatId> = emptySet(),
    enabled: (Seat) -> Boolean = { true },
    hint: (Seat) -> String? = { null },
    description: (Seat) -> String = { it.name },
) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    seats.forEach { seat ->
        val tap: (() -> Unit)? = onChoose?.let { choose -> { choose(seat) } }
        Chip(seat.name, seat.id in chosen, tap, enabled(seat), hint(seat), description(seat)) {
            SeatGlyph(seat.color)
        }
    }
}

/**
 * Two to five settings or views of which one is on, all equally wide: as wide as the longest label needs, or as the
 * [modifier] says. A null [selected] is a question not answered yet. [leading] stands before a label, such as the glyph
 * of a player.
 */
@Composable
fun <T> Segments(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: ((T) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: (T) -> String = label,
    leading: (@Composable (T) -> Unit)? = null,
) = Row(
    // The intrinsic widths make the weights share the widest one's width, and not all there is.
    modifier.width(IntrinsicSize.Max).height(IntrinsicSize.Min).tile().selectableGroup(),
) {
    val line = MaterialTheme.colorScheme.outline
    options.forEachIndexed { index, option ->
        val on = option == selected
        // The outline of the chosen one parts it from its neighbours.
        val parted = index > 0 && !on && options[index - 1] != selected
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .tappable()
                .drawBehind { if (parted) divider(line) }
                .tile(on, ground = Color.Transparent, line = null)
                .then(
                    if (onSelect == null) {
                        Modifier.semantics(mergeDescendants = true) { this.selected = on }
                    } else {
                        Modifier.selectable(on, enabled, Role.RadioButton) { onSelect(option) }
                    },
                )
                .described(description(option))
                .alpha(if (enabled || on || onSelect == null) 1f else FAINT)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (leading == null) {
                SegmentLabel(label(option), on)
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading(option)
                    Box(contentAlignment = Alignment.Center) { SegmentLabel(label(option), on) }
                }
            }
        }
    }
}

/** Both texts lie on each other in the box around them. */
@Composable
private fun SegmentLabel(label: String, on: Boolean) {
    // As wide as when it is chosen, so that an answer moves nothing.
    Text(label, Modifier.alpha(0f).clearAndSetSemantics {}, style = chipText(chosen = true))
    Text(label, textAlign = TextAlign.Center, style = chipText(on))
}

/** Between two options, on the left edge of the second. */
private fun DrawScope.divider(color: Color) {
    val inset = 12.dp.toPx()
    drawRect(color, Offset(0f, inset), Size(1.dp.toPx(), size.height - 2 * inset))
}

/** A setting on or off among others of its kind. */
@Composable
fun ToggleChip(text: String, on: Boolean, onToggle: () -> Unit) = Chip(text, on, onToggle)
