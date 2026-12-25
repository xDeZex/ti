package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.catalog.Catalog
import orrery.catalog.CombatScope
import orrery.combat.Course
import orrery.combat.FightCommand
import orrery.combat.naming

/** The longest name a card can be given. */
private const val LONGEST = 40

/** How many names are offered at a time. */
private const val OFFERED = 6

/**
 * Every card played in the battle, by round, and what it did. Which card it was is asked nowhere else, since it changes
 * nothing: here it can be said at any time afterwards.
 */
@Composable
internal fun PlaysSheet(catalog: Catalog, course: Course, onName: (FightCommand.Name) -> Unit, onClose: () -> Unit) {
    val plays = remember(course) { course.logged() }
    var naming by rememberKept(
        course.now,
        write = { it?.place ?: -1 },
        read = { place -> plays.firstOrNull { it.place == place } },
    ) { null }
    var typed by rememberKept(course.now, write = { it }, read = { it as String }) { "" }
    val asked = naming?.let { meant -> plays.firstOrNull { it.isPlayOf(meant) } }
    // A step back, here or on another device, can put another play in its place.
    SideEffect { if (asked == null) naming = null }
    if (asked == null) {
        Sheet("Cards played", onClose, long = true) {
            plays.groupBy { it.stage }.forEach { (stage, played) ->
                Section(stage) {
                    played.forEach { play ->
                        ListRow(
                            play.text,
                            {
                                typed = play.card.card.orEmpty()
                                naming = play
                            },
                            support = "${play.card.side.label} · ${play.card.card ?: "card not named"}",
                            trailing = { Chevron() },
                        )
                    }
                }
            }
        }
    } else {
        val name = { card: String ->
            onName(course.now.naming(asked.place, card))
            naming = null
        }
        Sheet(
            "Which card was it?",
            { naming = null },
            act = { PrimaryButton("Done", { name(typed) }, Modifier.fillMaxWidth()) },
        ) {
            Text(asked.text, style = MaterialTheme.typography.bodyLarge)
            SearchField("Card or ability", typed) { typed = it.take(LONGEST) }
            val used = plays.mapNotNull { it.card.card }.distinct()
            val offered = remember(typed, used) { catalog.cardNames(typed, used) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                offered.forEach { SecondaryButton(it, { name(it) }) }
            }
        }
    }
}

/** Whether this is the play that [other] was, whatever either card is called. */
private fun Logged.isPlayOf(other: Logged) =
    place == other.place && card.round == other.card.round && card.side == other.card.side &&
        card.play == other.card.play

/** Names that have what was [typed] in them, or while nothing is, those [used] in this battle. */
private fun Catalog.cardNames(typed: String, used: List<String>): List<String> {
    val sought = typed.trim()
    if (sought.isEmpty()) return used.take(OFFERED)
    val known = combatModifiers.filter { it.current && it.scope != CombatScope.Ground }
        // Some say how many there are of them, or share an entry.
        .flatMap { it.name.split(" / ") }.map { it.substringBefore(" (") }
    return (used + known).distinct().filter { it.contains(sought, ignoreCase = true) && it != sought }
        .sortedBy { !it.startsWith(sought, ignoreCase = true) }.take(OFFERED)
}
