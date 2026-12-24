package orrery.app.ui.players

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.app.ui.design.unlessReadOnly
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

/** As many matches as are a short scroll above a phone's keyboard. */
private const val MATCHES = 8

/** The seat's planets; keeping them is optional. */
@Composable
internal fun PlanetList(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Section("Planets", action = { AddAction("Add planet to ${seat.name}") { adding = true } }) {
        val held = state.planetsOf(seat.id)
        if (held.isEmpty()) Line("None tracked") else Totals(state, seat)
        held.forEach { PlanetRow(seat, it, onAct) }
    }
    if (adding) {
        AddSheet("add planet", seat, { adding = false }) { Found(state, seat, onAct) }
    }
}

@Composable
private fun Totals(state: GameState, seat: Seat) {
    val all = state.planetValues(seat.id)
    val ready = state.planetValues(seat.id, readyOnly = true)
    val said = "${seat.name} has ${ready.resources} of ${all.resources} resources " +
        "and ${ready.influence} of ${all.influence} influence ready"
    Padded {
        Text(
            "Ready: ${ready.resources}/${all.resources} resources · ${ready.influence}/${all.influence} influence",
            Modifier.semantics { contentDescription = said },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun PlanetRow(seat: Seat, held: HeldPlanet, onAct: (Command) -> Unit) {
    val planet = held.planet
    val toggle = if (held.exhausted) "Ready" else "Exhaust"
    val tap = unlessReadOnly { onAct { setPlanetExhausted(seat.id, planet.id, !held.exhausted) } }
    ListRow(
        planet.name,
        tap,
        if (tap == null) {
            Modifier
        } else {
            Modifier.semantics { contentDescription = "$toggle ${planet.name} for ${seat.name}" }
        },
        support = planet.worth() + if (held.exhausted) " · exhausted" else "",
        trailing = {
            if (tap != null) Text(toggle, style = MaterialTheme.typography.titleMedium)
            RemoveMenu(planet.name) { onAct { losePlanet(seat.id, planet.id) } }
        },
    )
}

@Composable
private fun Found(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField("Planet name", query, { query = it })
    val found = state.searchPlanets(query).filter { state.holderOf(it.id) != seat.id }
    if (found.isNotEmpty()) {
        Section(null) {
            found.take(MATCHES).forEach { planet ->
                val from = state.holderOf(planet.id)
                val holder = from?.let { " · held by ${state.nameOf(it)}" }.orEmpty()
                ListRow(
                    planet.name,
                    {
                        onAct { gainPlanet(seat.id, planet.id, from) }
                        query = ""
                    },
                    Modifier.semantics { contentDescription = "Add ${planet.name} to ${seat.name}$holder" },
                    support = planet.worth() + holder,
                )
            }
        }
    }
    if (found.size > MATCHES) Text("More match: type more of the name.", style = MaterialTheme.typography.bodyMedium)
    if (found.isEmpty() && query.isNotBlank()) {
        Text("No other planet by that name.", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Resources, influence and any technology specialty. */
private fun Planet.worth(): String {
    val specialties = techSpecialty.joinToString("") { " · ${it.name.lowercase()} specialty" }
    return "$resources res · $influence inf$specialties"
}
