package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import orrery.catalog.UnitProfile
import orrery.combat.Odds

@Composable
internal fun Result(odds: Odds?, rounds: Int?) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            if (odds == null) {
                Text("Add units to both sides", style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Chance("Attacker wins", odds.win)
                Chance("Defender wins", odds.lose)
                Chance("Both gone", odds.draw)
                if (rounds != null || percent(odds.undecided) > 0) Chance("Both remain", odds.undecided)
            }
            Text("Attacker keeps ${left(odds.attackersLeft)}", style = MaterialTheme.typography.bodyMedium)
            Text("Defender keeps ${left(odds.defendersLeft)}", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (odds.exact) "Exact. Units kept are averages." else "Simulated, good to about one point.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Chance(label: String, chance: Double) {
    val text = "${percent(chance)} %"
    Column(
        Modifier.clearAndSetSemantics { contentDescription = "$label $text" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private fun percent(chance: Double) = (chance * 100).roundToInt()

private const val WORTH_SHOWING = 0.05

private fun left(units: Map<UnitProfile, Double>): String = units.filterValues { it >= WORTH_SHOWING }
    .map { (card, count) -> "${String.format(Locale.ROOT, "%.1f", count)} ${card.name}" }
    .joinToString()
    .ifEmpty { "nothing" }
