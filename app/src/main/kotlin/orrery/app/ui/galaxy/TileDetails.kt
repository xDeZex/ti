package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.grouped
import orrery.catalog.Planet
import orrery.catalog.SystemType
import orrery.galaxy.Tile

/** What is in one system. */
@Composable
internal fun TileDetails(tile: Tile, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().grouped(), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tile ${tile.id}",
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            IconAction(OrreryIcons.Close, "Close", onClose)
        }
        Column {
            Text("${typeName(tile.type)} · ${tile.box.label}")
            tile.homeFaction?.let { Text("Home system of $it") }
            val wormholes = tile.system.wormholes
            if (wormholes.isNotEmpty()) Text("Wormholes: ${wormholes.joinToString { words(it.name) }}")
            val anomalies = tile.system.anomalies
            if (anomalies.isNotEmpty()) Text("Anomalies: ${anomalies.joinToString { words(it.name) }}")
        }
        if (tile.planets.isEmpty()) Text("No planets") else Cards("Planets", tile.planets)
        if (tile.spaceStations.isNotEmpty()) Cards("Space stations", tile.spaceStations)
    }
}

@Composable
private fun Cards(title: String, cards: List<Planet>) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    cards.forEach { card ->
        Column {
            Text(card.name, style = MaterialTheme.typography.titleMedium)
            Text("Resources ${card.resources} · Influence ${card.influence}")
            if (card.traits.isNotEmpty()) Text("Traits: ${card.traits.joinToString { words(it.name) }}")
            if (card.techSpecialty.isNotEmpty()) {
                Text("Tech specialty: ${card.techSpecialty.joinToString { words(it.name) }}")
            }
            if (card.legendary) {
                val ability = card.legendaryAbility
                Text(if (ability == null) "Legendary" else "Legendary: ${ability.name}")
                ability?.let { Text(it.summary) }
            }
        }
    }
}

/** A tile's type, which for the three common ones is the colour of its back. */
internal fun typeName(type: SystemType): String = when (type) {
    SystemType.Blue, SystemType.Red, SystemType.Green -> "${words(type.name)} back"
    else -> "${words(type.name)} tile"
}

private val wordStart = Regex("(?<=.)(?=[A-Z])")

/** A name from the catalog as words: "AsteroidField" reads "Asteroid field". */
internal fun words(name: String): String =
    name.split(wordStart).joinToString(" ").lowercase().replaceFirstChar(Char::uppercase)
