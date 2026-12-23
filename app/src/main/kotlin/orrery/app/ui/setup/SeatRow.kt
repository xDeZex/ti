package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.tappable
import orrery.game.PlayerColor
import orrery.game.Seat

/**
 * One player's place in a form: colour, [name] field, faction and, once there is one, its checklist; then [extras]
 * below. [coloring] opens the eight colours.
 */
@Composable
internal fun SeatRow(
    seat: Seat,
    faction: String?,
    coloring: Boolean,
    name: @Composable () -> Unit,
    onColoring: () -> Unit,
    onColor: (PlayerColor) -> Unit,
    onFaction: () -> Unit,
    onChecklist: () -> Unit,
    modifier: Modifier = Modifier,
    extras: @Composable () -> Unit = {},
) {
    val number = seat.id.index + 1
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            ColorButton(seat.color, "Colour of player $number: ${seat.color.name}", coloring, onColoring)
            Column(Modifier.weight(1f)) {
                name()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Action(
                            faction ?: "Choose faction",
                            "Faction of player $number: ${faction ?: "none"}",
                            onFaction,
                        )
                    }
                    if (faction != null) Action("Checklist", "Setup checklist of player $number", onChecklist)
                }
            }
        }
        if (coloring) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerColor.entries.forEach { color ->
                    ColorButton(color, color.name, color == seat.color) { onColor(color) }
                }
            }
        }
        extras()
    }
}

/** The field a player's name is typed into. */
@Composable
internal fun NameInput(
    name: String,
    seat: Seat,
    onName: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val description = "Name of player ${seat.id.index + 1}"
    OutlinedTextField(
        name,
        onName,
        modifier.fillMaxWidth().tappable().semantics { contentDescription = description },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
        keyboardActions = keyboardActions,
    )
}

@Composable
private fun Action(text: String, description: String, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier.tappable().semantics { contentDescription = description },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
