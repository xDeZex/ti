package orrery.app.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import orrery.app.wakesOnTouch
import orrery.game.Seat

@Composable
internal fun rowHeight(): Dp = max(MinHeight, touchTarget())

/** What a row holds, side by side; [words] take the width the others leave. */
@Composable
private fun Line(
    modifier: Modifier,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    words: @Composable () -> Unit,
) = Row(
    modifier.heightIn(min = rowHeight()).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    leading?.invoke()
    Column(Modifier.weight(1f)) { words() }
    trailing?.invoke()
}

/**
 * A thing to open or to pick, tapped anywhere on its width. Without an [onClick] it only informs and stands on the
 * group's ground. A row that leads to a place has [Chevron] as its [trailing].
 */
@Composable
fun ListRow(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    support: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    saidByRow: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val ground = when {
        selected -> colors.surfaceContainerHighest
        onClick == null -> colors.surfaceContainerLow
        else -> colors.surfaceContainer
    }
    val line = if (selected) chosenLine() else itemLine().takeIf { onClick != null }
    val tap = if (onClick == null) {
        Modifier.semantics { if (!enabled) disabled() }
    } else {
        Modifier.clickable(enabled, role = Role.Button, onClick = onClick)
    }
    val chosen = if (selected) Modifier.semantics { this.selected = true } else Modifier
    Line(
        modifier
            .fillMaxWidth()
            .rowGround(ground, line, rounded = selected)
            .then(tap)
            .then(chosen)
            .alpha(if (enabled) 1f else FAINT),
        leading,
        trailing,
    ) {
        Text(title, Modifier.hidden(saidByRow), style = MaterialTheme.typography.titleMedium)
        if (support != null) Text(support, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Says that a row opens something. */
@Composable
fun Chevron() = Icon(OrreryIcons.Chevron, contentDescription = null, Modifier.size(20.dp))

/** How a seat stands in the turn order. An active one has the brass outline; the rest say it, but for [Waiting]. */
enum class SeatState(internal val word: String? = null) {
    Active,
    Next("Next"),
    Waiting,
    Passed("Passed"),
    Out("Eliminated"),
}

/**
 * A player in a list. Within a [Section] the brass outline moves to the seat that becomes active. [pointsDescription]
 * says whose points they are where they would otherwise be a bare number: "Anna has 3". Where the row is [saidByRow], a
 * description of the whole that names the player and the points, TalkBack does not hear them a second time. [activeSays]
 * is what it hears of the active seat where that is not whose turn it is.
 */
@Composable
fun SeatRow(
    seat: Seat,
    state: SeatState,
    modifier: Modifier = Modifier,
    support: String? = null,
    points: Int? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    pointsDescription: Boolean = false,
    saidByRow: Boolean = false,
    activeSays: String = THEIR_TURN,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val active = state == SeatState.Active
    val gone = state == SeatState.Passed || state == SeatState.Out
    val group = LocalGroup.current
    if (group != null) {
        DisposableEffect(group, seat.id, active) {
            if (active) group.active = seat.id
            // Not when another row has taken it over since.
            onDispose { if (active && group.active == seat.id) group.active = null }
        }
    }
    val line: BorderStroke? = when {
        active -> activeLine().takeIf { group == null }
        else -> itemLine().takeIf { onClick != null }
    }
    val ground = if (onClick == null) colors.surfaceContainerLow else colors.surfaceContainer
    val tap = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    val ink = if (gone) colors.dim else colors.onSurface
    Line(
        modifier
            .fillMaxWidth()
            .rowGround(ground, line, rounded = active, key = seat.id)
            .then(tap)
            // Without a tap nothing would gather the row, and the turn would be a stop of its own.
            .then(if (active && onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier)
            .onTurn(active, activeSays),
        leading = {
            SeatGlyph(
                seat.color,
                Modifier.size(28.dp).alpha(if (gone) DIM else 1f).semantics {
                    contentDescription =
                        "${seat.color.name} pieces"
                },
            )
        },
        trailing = {
            if (points != null) {
                val described = if (pointsDescription) {
                    Modifier.semantics { contentDescription = "${seat.name} has $points" }
                } else {
                    Modifier
                }
                Text("$points", described.hidden(saidByRow), color = ink, style = type.headlineSmall)
            }
            trailing?.invoke()
        },
    ) {
        Text(
            seat.name,
            Modifier.hidden(saidByRow),
            // A list has the height for two lines, so the name only shrinks where a word would break.
            autoSize = NameSize(type.titleLarge.fontSize, single = 1f, stacked = 1f),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = type.titleLarge.forName(),
        )
        val under = listOfNotNull(state.word, support).joinToString(" · ")
        if (under.isNotEmpty()) {
            Text(under, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.bodyMedium)
        }
    }
}

/** Kept from TalkBack, which has it from what stands around it. */
fun Modifier.hidden(hidden: Boolean): Modifier = if (hidden) semantics { hideFromAccessibility() } else this

/** A setting that is on or off, switched anywhere on the row. Without an [onChange] it only says which. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: ((Boolean) -> Unit)?, support: String? = null) {
    val colors = MaterialTheme.colorScheme
    val tap = if (onChange == null) {
        Modifier.semantics(mergeDescendants = true) { toggleableState = ToggleableState(checked) }
    } else {
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)
    }
    Line(
        Modifier
            .fillMaxWidth()
            .rowGround(
                if (onChange == null) colors.surfaceContainerLow else colors.surfaceContainer,
                itemLine().takeIf { onChange != null },
            )
            .then(tap),
        leading = null,
        trailing = {
            Switch(
                checked,
                onCheckedChange = null,
                // Material's is brass when on.
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onSurface,
                    checkedTrackColor = colors.surfaceContainerHighest,
                    checkedBorderColor = colors.onSurface,
                    uncheckedThumbColor = colors.dim,
                    uncheckedTrackColor = colors.surfaceContainer,
                    uncheckedBorderColor = colors.dim,
                ),
            )
        },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (support != null) Text(support, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One act of a menu, or of a bar. In a menu it has the glyph of the [seat] it names. */
data class MenuAct(val text: String, val icon: ImageVector? = null, val seat: Seat? = null, val run: () -> Unit)

/**
 * What is rarely done to one [item], or undoes it: out of the way of the taps that count. All of it acts, so a game that
 * is only looked at has no such menu.
 */
@Composable
fun RowMenu(item: String, acts: List<MenuAct>) = Menu("More: $item", if (LocalReadOnly.current) emptyList() else acts)

@Composable
internal fun Menu(description: String, acts: List<MenuAct>) {
    if (acts.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(OrreryIcons.More, description) { open = true }
        DropdownMenu(open, { open = false }, Modifier.wakesOnTouch().grouped(), border = itemLine()) {
            // Over a flat table it opens towards whoever opened it.
            TurnedAsOpener {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    acts.forEach { act ->
                        val icon = act.icon
                        DropdownMenuItem(
                            text = { Text(act.text, style = MaterialTheme.typography.bodyLarge) },
                            onClick = {
                                open = false
                                act.run()
                            },
                            Modifier.heightIn(min = touchTarget()),
                            leadingIcon = when {
                                act.seat != null -> ({ SeatGlyph(act.seat.color) })
                                icon != null -> ({ Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface) })
                                else -> null
                            },
                        )
                    }
                }
            }
        }
    }
}
