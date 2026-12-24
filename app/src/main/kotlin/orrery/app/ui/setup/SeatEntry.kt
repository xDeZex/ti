package orrery.app.ui.setup

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.chosenLine
import orrery.app.ui.design.fieldColors
import orrery.app.ui.design.itemLine
import orrery.app.ui.design.tappable
import orrery.app.ui.design.touchTarget
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.defaultSeats

/**
 * One seat in a list of them, a child of a section: a row that opens in place. [under] stays below the row, open or
 * not. Open, the row, what is under it and the [editor] are framed together, so that no control is between two names.
 */
@Composable
internal fun SeatEntry(
    seat: Seat,
    state: SeatState,
    support: String,
    open: Boolean,
    onToggle: () -> Unit,
    under: @Composable () -> Unit = {},
    editor: @Composable ColumnScope.() -> Unit,
) {
    val frame = if (open) Modifier.border(chosenLine(), MaterialTheme.shapes.medium) else Modifier
    Column(frame, Arrangement.spacedBy(1.dp)) {
        SeatRow(
            seat,
            state,
            support = support,
            onClick = onToggle,
            trailing = {
                if (open) {
                    Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp))
                } else {
                    Chevron()
                }
            },
        )
        under()
        if (open) editor()
    }
}

/** The name field and the eight colours of an open seat. */
@Composable
internal fun NameAndColor(seat: Seat, onColor: (PlayerColor) -> Unit, name: @Composable () -> Unit) = Padded {
    name()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayerColor.entries.forEach { color ->
            ColorButton(color, color.name, color == seat.color) { onColor(color) }
        }
    }
    // In words too: some of the colours look alike, and it has to match the player's plastic.
    Text("Colour: ${seat.color.name}", style = MaterialTheme.typography.bodyLarge)
}

/** The faction of an open seat, with its checklist once there is one. */
@Composable
internal fun FactionRow(number: Int, faction: String?, onFaction: (() -> Unit)?) = ListRow(
    "Faction",
    onFaction,
    Modifier.semantics { contentDescription = "Faction of player $number: ${faction ?: "none"}" },
    support = faction ?: "none",
    trailing = onFaction?.let { { Chevron() } },
)

@Composable
internal fun ChecklistRow(number: Int, onChecklist: () -> Unit) = ListRow(
    "Checklist",
    onChecklist,
    Modifier.semantics { contentDescription = "Setup checklist of player $number" },
    support = "What to take and place before the game",
    trailing = { Chevron() },
)

/** What a field shows of this seat's name: nothing of the default one, which would have to be erased first. */
internal fun Seat.typedName(): String = name.takeUnless { it == defaultName(id) }.orEmpty()

private fun defaultName(seat: SeatId): String = defaultSeats(SEAT_COUNTS.last)[seat.index].name

/** The field a player's name is typed into; empty, it says what the player is called without one. */
@Composable
internal fun NameInput(
    name: String,
    seat: Seat,
    onName: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val description = "Name of player ${seat.id.index + 1}"
    OutlinedTextField(
        name,
        onName,
        modifier.fillMaxWidth().tappable().semantics { contentDescription = description },
        label = { Text("Name") },
        placeholder = { Text(defaultName(seat.id)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
        keyboardActions = keyboardActions,
        colors = fieldColors(),
    )
}

/** One player colour as its glyph, to be chosen. */
@Composable
private fun ColorButton(color: PlayerColor, description: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier
            .size(touchTarget())
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainer,
        border = if (selected) chosenLine() else itemLine(),
    ) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            SeatGlyph(color, Modifier.size(32.dp))
        }
    }
}
