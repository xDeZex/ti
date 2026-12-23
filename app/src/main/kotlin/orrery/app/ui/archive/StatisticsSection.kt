package orrery.app.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale
import orrery.catalog.Catalog
import orrery.store.ArchiveStatistics
import orrery.store.PointsKind
import orrery.store.Tally

/** What the saved games add up to. Nothing while there is none. [catalog] names the factions and point sources. */
@Composable
fun StatisticsSection(archive: ArchiveStatistics, catalog: Catalog, modifier: Modifier = Modifier) {
    val statistics = archive.statistics
    val damaged = archive.damaged.size
    if (statistics.finished + statistics.running + damaged == 0) return
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        Text("Statistics", style = MaterialTheme.typography.headlineMedium)
        Line("${statistics.finished} finished, ${statistics.running} running")
        if (damaged == 1) Line("1 damaged game is not counted.")
        if (damaged > 1) Line("$damaged damaged games are not counted.")
        statistics.averageRounds?.let { Line("Average length: ${"%.1f".format(Locale.ENGLISH, it)} rounds") }
        Tallies("Wins by player", statistics.players) { it }
        Tallies("Wins by faction", statistics.factions) { id ->
            catalog.factions.firstOrNull { it.id == id }?.name ?: id.value
        }
        if (statistics.points.isNotEmpty()) {
            Title("Points by source")
            statistics.points.forEach { (kind, points) -> Line("${kind.label(catalog)}: $points") }
        }
    }
}

@Composable
private fun <K> Tallies(title: String, tallies: List<Tally<K>>, name: (K) -> String) {
    if (tallies.isEmpty()) return
    Title(title)
    tallies.forEach { Line("${name(it.key)}: ${count(it.wins, "win")} in ${count(it.games, "game")}") }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Line(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

private fun count(number: Int, noun: String) = "$number $noun" + if (number == 1) "" else "s"

private fun PointsKind.label(catalog: Catalog): String = when (this) {
    PointsKind.Objectives -> "Objectives"
    PointsKind.Custodians -> "Custodians"
    PointsKind.Imperial -> "Imperial"
    is PointsKind.Named -> catalog.vpSources.firstOrNull { it.id == id }?.name ?: id.value
    PointsKind.Manual -> "Added by hand"
}
