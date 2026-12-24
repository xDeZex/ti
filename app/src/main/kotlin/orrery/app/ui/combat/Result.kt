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

/** Instead of the way to a battle that others fight with another version of the app. */
@Composable
internal fun UnreadableRow() = ListRow(
    "A battle that this app cannot show",
    onClick = null,
    support = "Another version of Orrery began it. Update Orrery on every device to see it on all of them.",
)

/** The battle that a new one would take the place of. */
enum class Kept { None, Here, Elsewhere }

/** From the odds to a battle of their own, which takes the place of one that is [kept]. */
@Composable
internal fun FightRow(kept: Kept, onFight: () -> Unit) = ListRow(
    "Fight it out",
    onFight,
    support = when (kept) {
        Kept.None -> "Roll the dice, round by round"
        Kept.Here -> "Takes the place of the battle above"
        Kept.Elsewhere -> "Takes the place of a battle begun elsewhere"
    },
    trailing = { Chevron() },
)

/** Back to a [battle] that was left, whether it is over or not. The odds may be for [others] by now. */
@Composable
internal fun BattleRow(battle: Course, others: Boolean, onBattle: () -> Unit) = ListRow(
    if (battle.now.step == null) "See how it ended" else "Continue the battle",
    onBattle,
    support = battle.place() + if (others) " · with other fleets than here" else "",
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
