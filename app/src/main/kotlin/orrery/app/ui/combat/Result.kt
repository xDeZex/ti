package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import orrery.app.ui.design.LocalRail
import orrery.app.ui.design.dim
import orrery.app.ui.design.grouped
import orrery.catalog.UnitProfile
import orrery.combat.Course
import orrery.combat.Odds

/**
 * What is likely, unless ships come in [damaged], and under it the [way] back to a battle that is there. While
 * the odds are [working] out, [odds] are those of the sides before, and look it.
 */
@Composable
internal fun Result(
    odds: Odds?,
    rounds: Int?,
    damaged: Boolean,
    working: Boolean = false,
    way: (@Composable () -> Unit)? = null,
) {
    Card {
        // In a column beside the fleets of a phone on its side, little shows without scrolling.
        val beside = LocalLow.current && LocalRail.current
        val likely = @Composable {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (odds == null) {
                    Text(
                        when {
                            damaged -> "No odds with damaged units: they count every unit as whole"
                            working -> WORKING
                            else -> "Add units to both sides"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Chances(odds, rounds, working)
                    if (!beside) Survivors(odds, working)
                }
            }
        }
        if (LocalLow.current && !LocalRail.current && way != null) {
            // No height for a row below: the units must still show under the card.
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(3f)) { likely() }
                Box(Modifier.weight(2f)) { way() }
            }
        } else {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                likely()
                way?.invoke()
                if (beside && odds != null) Survivors(odds, working)
            }
        }
    }
}

/** In the place of the odds, on the face that begins a battle: what is [missing] for one, and the [ways] to one. */
@Composable
internal fun Ways(missing: String?, ways: List<@Composable () -> Unit>) {
    if (missing == null && ways.isEmpty()) return
    Card {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            if (missing != null) Text(missing, style = MaterialTheme.typography.bodyLarge)
            ways.forEach { it() }
        }
    }
}

/** The way [back] to a battle from the odds, which are not those of the battle. */
@Composable
internal fun OfTheSides(back: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        "Odds of the sides as entered, not of the battle as it stands.",
        style = MaterialTheme.typography.bodySmall,
    )
    back()
}

@Composable
private fun Card(content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth().grouped(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    content = content,
)

/** As far apart as there is room, and never touching. */
private object Apart : Arrangement.Horizontal by Arrangement.SpaceBetween {
    override val spacing = 8.dp
}

/** In one line, or in two where large text leaves no room for that. */
@Composable
private fun Chances(odds: Odds, rounds: Int?, old: Boolean) = Faded(old) {
    FlowRow(Modifier.fillMaxWidth(), Apart, Arrangement.spacedBy(8.dp)) {
        Chance("Attacker wins", odds.win, old)
        Chance("Defender wins", odds.lose, old)
        Chance("Both gone", odds.draw, old)
        if (rounds != null || percent(odds.undecided) > 0) Chance("Both remain", odds.undecided, old)
    }
}

/** What each side is likely to keep, and how good the numbers are. */
@Composable
private fun Survivors(odds: Odds, old: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Faded(old) {
        Text("Attacker keeps ${left(odds.attackersLeft)}", style = MaterialTheme.typography.bodyMedium)
        Text("Defender keeps ${left(odds.defendersLeft)}", style = MaterialTheme.typography.bodyMedium)
    }
    // In the place of the line on how good the numbers are, so that nothing moves.
    Text(
        when {
            old -> WORKING
            odds.exact -> "Exact. Units kept are averages."
            else -> "Simulated, good to about one point."
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Numbers that are [old] look it. */
@Composable
private fun Faded(old: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalContentColor provides if (old) MaterialTheme.colorScheme.dim else LocalContentColor.current,
    content = content,
)

/** Instead of the way to a battle that others fight with another version of the app. */
@Composable
internal fun UnreadableRow() = ListRow(
    "A battle that this app cannot show",
    onClick = null,
    support = "Another version of Orrery began it. If every device is up to date, start a new one.",
)

/** In the place of a battle that was saved and cannot be read, mostly after an update. */
@Composable
internal fun LostRow(onSeen: () -> Unit) {
    LaunchedEffect(Unit) { onSeen() }
    ListRow(
        "The battle saved here is gone",
        onClick = null,
        support = "This version of Orrery cannot read it, which can happen with an update.",
    )
}

/** The battle that a new one would take the place of. */
enum class Kept { None, Here, Elsewhere }

/** Begins a battle, which takes the place of one that is [kept]. */
@Composable
internal fun FightRow(kept: Kept, onFight: () -> Unit) = ListRow(
    "Start the battle",
    onFight,
    support = when (kept) {
        Kept.None -> "Roll the dice, round by round"
        Kept.Here -> "Takes the place of the battle above"
        Kept.Elsewhere -> "Takes the place of a battle begun elsewhere"
    },
    trailing = { Chevron() },
)

/** Has [battle] again, which another took the place of or Done put away; [short] without saying how far it came. */
@Composable
internal fun LastBattleRow(battle: Course, short: Boolean, onBringBack: () -> Unit) = ListRow(
    "Bring back the last battle",
    onBringBack,
    support = battle.place().takeUnless { short },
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
private fun Chance(label: String, chance: Double, old: Boolean) {
    val text = "${percent(chance)} %"
    val said = if (old) "$label $text, before the change" else "$label $text"
    Column(
        Modifier.clearAndSetSemantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private const val WORKING = "Working out the odds"

private fun percent(chance: Double) = (chance * 100).roundToInt()

private const val WORTH_SHOWING = 0.05

private fun left(units: Map<UnitProfile, Double>): String = units.filterValues { it >= WORTH_SHOWING }
    .map { (card, count) -> "${String.format(Locale.ROOT, "%.1f", count)} ${card.name}" }
    .joinToString()
    .ifEmpty { "nothing" }
