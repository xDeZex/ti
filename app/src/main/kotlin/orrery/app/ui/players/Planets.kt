package orrery.app.ui.players

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Key
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.touchTarget
import orrery.catalog.Planet
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.sheet.HeldPlanet
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.holderOf
import orrery.game.sheet.losePlanet
import orrery.game.sheet.planetValues
import orrery.game.sheet.planetsOf
import orrery.game.sheet.searchPlanets
import orrery.game.sheet.setPlanetExhausted

/** As many matches as fit above a phone's keyboard with a little scrolling. */
private const val MATCHES = 8

/** The seat's planets; keeping them is optional. */
@Composable
internal fun PlanetList(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Planets", style = MaterialTheme.typography.titleLarge)
        val held = state.planetsOf(seat.id)
        if (held.isNotEmpty()) Totals(state, seat)
        held.forEach { PlanetRow(state, seat, it, onAct) }
        AddPlanet(state, seat, onAct)
    }
}

@Composable
private fun Totals(state: GameState, seat: Seat) {
    val all = state.planetValues(seat.id)
    val ready = state.planetValues(seat.id, readyOnly = true)
    val said = "${seat.name} has ${ready.resources} of ${all.resources} resources " +
        "and ${ready.influence} of ${all.influence} influence ready"
    Text(
        "Ready: ${ready.resources}/${all.resources} resources · ${ready.influence}/${all.influence} influence",
        Modifier.semantics { contentDescription = said },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun PlanetRow(state: GameState, seat: Seat, held: HeldPlanet, onAct: (Command) -> Unit) {
    val planet = held.planet
    val target = touchTarget()
    val toggle = if (held.exhausted) "Ready" else "Exhaust"
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(planet.name, style = MaterialTheme.typography.titleMedium)
            val exhausted = if (held.exhausted) " · exhausted" else ""
            Text(planet.worth() + exhausted, style = MaterialTheme.typography.bodyMedium)
        }
        QuietButton(
            toggle,
            { onAct { setPlanetExhausted(seat.id, planet.id, !held.exhausted) } },
            Modifier.widthIn(min = 112.dp).semantics { contentDescription = "$toggle ${planet.name} for ${seat.name}" },
        )
        Key(
            "×",
            { onAct { losePlanet(seat.id, planet.id) } },
            Modifier.size(target),
            description = "Remove ${planet.name} from ${seat.name}",
        )
    }
}

@Composable
private fun AddPlanet(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var adding by rememberSaveable(seat.id.index) { mutableStateOf(false) }
    var query by rememberSaveable(seat.id.index) { mutableStateOf("") }
    if (!adding) {
        QuietButton(
            "Add planet",
            { adding = true },
            Modifier.semantics { contentDescription = "Add planet to ${seat.name}" },
        )
        return
    }
    OutlinedTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        label = { Text("Planet name") },
        singleLine = true,
    )
    val found = state.searchPlanets(query).filter { state.holderOf(it.id) != seat.id }
    found.take(MATCHES).forEach { planet ->
        val holder = state.holderOf(planet.id)?.let { " · held by ${state.nameOf(it)}" }.orEmpty()
        QuietButton(
            "${planet.name} · ${planet.worth()}$holder",
            {
                onAct { gainPlanet(seat.id, planet.id) }
                query = ""
            },
            Modifier.fillMaxWidth().semantics { contentDescription = "Add ${planet.name} to ${seat.name}$holder" },
        )
    }
    if (found.size > MATCHES) Text("More match: type more of the name.", style = MaterialTheme.typography.bodyMedium)
    if (found.isEmpty() && query.isNotBlank()) {
        Text("No other planet by that name.", style = MaterialTheme.typography.bodyMedium)
    }
    QuietButton(
        "Done adding",
        {
            adding = false
            query = ""
        },
    )
}

/** Resources, influence and any technology specialty. */
private fun Planet.worth(): String {
    val specialties = techSpecialty.joinToString("") { " · ${it.name.lowercase()} specialty" }
    return "$resources res · $influence inf$specialties"
}
