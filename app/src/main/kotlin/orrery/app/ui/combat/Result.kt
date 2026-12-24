package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.grouped
import orrery.catalog.UnitProfile
import orrery.combat.Odds

/** What is likely, unless ships come in [damaged], and under it the way to the [fight], where there can be one. */
@Composable
internal fun Result(odds: Odds?, rounds: Int?, damaged: Boolean, fight: (@Composable () -> Unit)? = null) {
    Surface(
        Modifier.fillMaxWidth().grouped(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val likely = @Composable {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (odds == null) {
                    Text(
                        if (damaged) {
                            "No odds with damaged ships: they count every ship as whole"
                        } else {
                            "Add units to both sides"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Chances(odds, rounds)
                }
            }
        }
        if (LocalLow.current && fight != null) {
            // No height for a row below: the units must still show under the card.
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(3f)) { likely() }
                Box(Modifier.weight(2f)) { fight() }
            }
        } else {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                likely()
                fight?.invoke()
            }
        }
    }
}

@Composable
private fun Chances(odds: Odds, rounds: Int?) {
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

/** From the odds to the battle itself, or back to one that has come to [round]. */
@Composable
internal fun FightRow(round: Int?, onFight: () -> Unit) = ListRow(
    if (round == null) "Fight it out" else "Continue the battle",
    onFight,
    support = if (round == null) "Roll the dice, round by round" else "Round $round",
    trailing = { Chevron() },
)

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
