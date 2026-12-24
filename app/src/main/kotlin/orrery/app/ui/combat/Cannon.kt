package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.dim
import orrery.app.ui.design.rowHeight
import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.Reply
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.changeable
import orrery.combat.holdsToCheck

// Space cannon fire: a step of its own before the first round, for one side after the other.

/** Space cannon are no part of a round, and nobody has to fire them. So in Fast as well each side is asked. */
internal val Moment.Ready.isCannon: Boolean get() = roll == RollType.SpaceCannon

/** The other answer of a side that can fire its space cannon; null when it rolls for something else. */
internal fun holdFire(course: Course, onCourse: (Course) -> Unit, moment: Moment.Ready): (@Composable () -> Unit)? {
    if (!moment.isCannon) return null
    return { SecondaryButton("Hold fire", { onCourse(course.act(course.now.holding(moment.due))) }) }
}

private fun Fight.holdsFire(side: Side): Boolean = plays.any { it.play == Play.HoldFire(side) }

/** Why [side] has rolled no cannon dice, or null when it has yet to. */
internal fun Fight.withoutCannonDice(side: Side): String? = when {
    holdsFire(side) -> "holds its fire"
    toRoll(side, RollType.SpaceCannon).isNotEmpty() -> null
    guns[side].orEmpty().isNotEmpty() -> "cannot fire"
    else -> "no cannon"
}

/** What the space cannon of the last roll came to: the hits, what was lost to them, and what has no room since. */
internal fun Fight.cannonFire(): List<String> {
    val salvo = Side.entries.firstNotNullOfOrNull(::changeable)?.takeIf { it.roll == RollType.SpaceCannon }
        ?: return emptyList()
    val target = salvo.side.enemy
    val made = if (salvo.hits == 0) "do not hit" else "make ${hitsText(salvo.hits)}"
    val hits = listOfNotNull(
        "${salvo.side.the.capital()}'s space cannon $made",
        changesToHits(salvo.side),
    ).joinToString()
    // Not before the owner has said all of it.
    if (steps.any { it is FightStep.TakeHits }) return listOf(hits)
    val answers = exchange.replies.filterIsInstance<Reply.Took>().filter { it.side == target }.map { it.losses }
    val lost = answers.flatMap { it.destroyed }.toSet()
    val sustained = answers.flatMap { it.sustained }.toSet() - lost
    val removed = exchange.replies.filterIsInstance<Reply.Followed>()
        .filter { it.side == target && it.effect == Aftermath.Capacity }.flatMap { it.ships }.toSet()
    return listOfNotNull(
        hits,
        "${target.label} loses ${kinds(target, lost)} to the space cannon".takeIf { lost.isNotEmpty() },
        "${kinds(target, sustained)} of ${target.the} damaged".takeIf { sustained.isNotEmpty() },
        // At the end that stands with how it ended.
        "${target.label} has no room for ${kinds(target, removed)}".takeIf { removed.isNotEmpty() && ending == null },
        target.toCheck().takeIf { ending == null && target in holdsToCheck() },
    )
}

/** What a side has to see to when nobody said what it carries. */
internal fun Side.toCheck(): String = "$label: see what the ships left can carry"

/** So many of each kind: which of them it was shows on the ships. */
private fun Fight.kinds(side: Side, ids: Set<Int>): String = (squads(side) + cargo(side))
    .associateWith { squad -> squad.ships.count { it.id in ids } }.filterValues { it > 0 }
    .map { (squad, count) -> "$count ${squad.card.name}" }.joinToString()

/** What fires beside the ships of [side]. It is no ship, so there is nothing to tap and nothing to lose. */
@Composable
internal fun Guns(fight: Fight, side: Side) {
    val due = fight.toRoll(side, RollType.SpaceCannon)
    fight.guns[side].orEmpty().forEach { squad -> Gun(squad, due.filter { it.card == squad.card }.map { it.needs }) }
}

@Composable
private fun Gun(squad: Squad, needs: List<Int>) = Box(
    Modifier.fillMaxWidth().heightIn(min = rowHeight()).padding(horizontal = 16.dp, vertical = 8.dp),
    Alignment.CenterStart,
) {
    FlowRow(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val type = MaterialTheme.typography
        val fire = if (needs.isEmpty()) "cannot fire" else dice(needs.size, needs.first())
        Text("${squad.standing} ${squad.card.name}", style = type.titleMedium)
        Text("$fire · cannot be hit here", color = MaterialTheme.colorScheme.dim, style = type.bodyMedium)
    }
}
