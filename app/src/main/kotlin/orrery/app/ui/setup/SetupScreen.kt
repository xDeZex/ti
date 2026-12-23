package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatGlyph
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.setup.recolored

private val TARGETS = listOf(10, 14)

/** [onStart] gets the first act of the new game. */
@Composable
fun SetupScreen(onStart: (List<GameEvent>) -> Unit, onBack: () -> Unit) {
    var count by remember { mutableIntStateOf(6) }
    var target by remember { mutableIntStateOf(TARGETS.first()) }
    // All eight, so that a name survives a lower count chosen by mistake.
    var seats by remember { mutableStateOf(defaultSeats(SEAT_COUNTS.last)) }
    var coloring by remember { mutableStateOf<SeatId?>(null) }

    fun start() {
        val names = defaultSeats(count).map { it.name }
        val players = seats.take(count).zip(names) { seat, name -> seat.copy(name = seat.name.trim().ifEmpty { name }) }
        val rules = RulesetConfig(pok = false, thundersEdge = false, vpTarget = target, galacticEvents = emptySet())
        onStart(createGame(players, rules))
    }

    val options: @Composable ColumnScope.() -> Unit = {
        QuietButton("Back", onBack)
        Text("New game", style = MaterialTheme.typography.displaySmall)
        Choice(SEAT_COUNTS.toList(), count, { "$it players" }) { count = it }
        Choice(TARGETS, target, { "$it points" }) { target = it }
    }
    val players: @Composable ColumnScope.() -> Unit = {
        Text("Clockwise around the table, speaker first", style = MaterialTheme.typography.bodyLarge)
        seats.take(count).forEach { seat ->
            Player(
                seat = seat,
                coloring = coloring == seat.id,
                onName = { name -> seats = seats.map { if (it.id == seat.id) it.copy(name = name) else it } },
                onColoring = { coloring = if (coloring == seat.id) null else seat.id },
                onColor = {
                    seats = seats.recolored(seat.id, it)
                    coloring = null
                },
            )
        }
    }
    Page { expanded ->
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    options()
                    PrimaryButton("Start", ::start)
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { players() }
            }
        } else {
            options()
            // Above the names: with the defaults nobody has to scroll.
            PrimaryButton("Start", ::start, Modifier.fillMaxWidth())
            players()
        }
    }
}

@Composable
private fun Choice(values: List<Int>, chosen: Int, label: (Int) -> String, onChoose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { value ->
            FilterChip(value == chosen, { onChoose(value) }, { Text(label(value)) }, Modifier.heightIn(min = 48.dp))
        }
    }
}

@Composable
private fun Player(
    seat: Seat,
    coloring: Boolean,
    onName: (String) -> Unit,
    onColoring: () -> Unit,
    onColor: (PlayerColor) -> Unit,
) {
    val number = seat.id.index + 1
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        ColorButton(seat.color, "Colour of player $number: ${seat.color.name}", coloring, onColoring)
        OutlinedTextField(
            seat.name,
            onName,
            Modifier.weight(1f).semantics { contentDescription = "Name of player $number" },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
    }
    if (coloring) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerColor.entries.forEach { color ->
                ColorButton(color, color.name, color == seat.color) { onColor(color) }
            }
        }
    }
}

@Composable
private fun ColorButton(color: PlayerColor, description: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier
            .size(64.dp)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainer,
    ) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            SeatGlyph(color, Modifier.size(32.dp))
        }
    }
}
