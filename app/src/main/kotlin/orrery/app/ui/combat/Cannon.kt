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
import orrery.combat.Battlefield
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.Reply
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.changeable
import orrery.combat.enemy
import orrery.combat.holdsToCheck

// Bombardment and space cannon before the first round, and an ambush at its start: each a step of its own, for one side
// after the other, that its owner may leave out.

/** Nobody has to bombard, fire space cannon or make an ambush. So in Fast as well each side is asked. */
internal val RollType.isOptional: Boolean get() = this == RollType.Ambush || this in firedFromBeside

/** The rolls that units beside the fight make too. */
internal val firedFromBeside = setOf(RollType.SpaceCannon, RollType.Bombardment)

/** The other answer of a side that need not roll; null when it has to. */
internal fun leaveOut(course: Course, onCourse: (Course) -> Unit, moment: Moment.Ready): (@Composable () -> Unit)? {
    if (!moment.roll.isOptional) return null
    val text = when (moment.roll) {
        RollType.Ambush -> "No ambush"
        RollType.Bombardment -> "No bombardment"
        else -> "Hold fire"
    }
    return { SecondaryButton(text, { onCourse(course.act(course.now.holding(moment.due))) }) }
}

private fun Fight.isAwaited(side: Side, roll: RollType): Boolean =
    FightStep.Roll(side, roll) in steps && toRoll(side, roll).isNotEmpty()

/** One play says both, and an ambush comes after the cannon. */
private fun Fight.holdsFire(side: Side): Boolean {
    val leavesOutAmbush = toRoll(side, RollType.Ambush).isNotEmpty() && !isAwaited(side, RollType.Ambush) &&
        salvos.none { it.side == side && it.roll == RollType.Ambush }
    return plays.count { it.play == Play.HoldFire(side) } > if (leavesOutAmbush) 1 else 0
}

/** That [side] makes no ambush, or null when it has yet to say so. */
internal fun Fight.withoutAmbush(side: Side): String? = "no ambush".takeUnless { isAwaited(side, RollType.Ambush) }

/** Why [side] has rolled no cannon dice, or null when it has yet to. */
internal fun Fight.withoutCannonDice(side: Side): String? = when {
    // Leaving out a bombardment is a play like holding fire.
    field == Battlefield.Ground && side == Side.Attacker -> "no cannon"

    holdsFire(side) -> "holds its fire"

    toRoll(side, RollType.SpaceCannon).isNotEmpty() -> null

    guns[side].orEmpty().isNotEmpty() -> "cannot fire"

    else -> "no cannon"
}

/**
 * What the space cannon or the ambush of the last roll came to: the hits, what was lost to them, and what has no room
 * since.
 */
internal fun Fight.fired(): List<String> {
    val salvo = Side.entries.firstNotNullOfOrNull(::changeable)?.takeIf { it.roll.isOptional } ?: return emptyList()
    val target = salvo.side.enemy
    val isCannon = salvo.roll == RollType.SpaceCannon
    val source = when (salvo.roll) {
        RollType.SpaceCannon -> "space cannon"
        RollType.Bombardment -> "bombardment"
        else -> "ambush"
    }
    val made = when {
        salvo.hits == 0 -> if (isCannon) "do not hit" else "does not hit"
        else -> "${if (isCannon) "make" else "makes"} ${hitsText(salvo.hits)}"
    }
    val hits = listOfNotNull(
        "${salvo.side.the.capital()}'s $source $made",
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
        "${target.label} loses ${kinds(target, lost)} to the $source".takeIf { lost.isNotEmpty() },
        "${kinds(target, sustained)} of ${target.the} damaged".takeIf { sustained.isNotEmpty() },
        // At the end that stands with how it ended.
        "${target.label} has no room for ${kinds(target, removed)}".takeIf { removed.isNotEmpty() && ending == null },
        target.toCheck().takeIf { isCannon && ending == null && target in holdsToCheck() },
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
internal fun Guns(fight: Fight, side: Side, roll: RollType) {
    val due = fight.toRoll(side, roll)
    fight.guns[side].orEmpty().forEach { squad ->
        val needs = due.filter { it.card == squad.card }.map { it.needs }
        // Ships above a planet are nothing to its cannon, nor a cannon to them.
        if (needs.isNotEmpty() || fight.field == Battlefield.Space) Gun(squad, needs)
    }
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
