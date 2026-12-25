package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Segments
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.grouped
import orrery.catalog.RollType
import orrery.combat.Battlefield
import orrery.combat.Course
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.Moment
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.holdsToCheck
import orrery.combat.isAssault
import orrery.combat.isBetweenRounds
import orrery.combat.isOptional
import orrery.combat.rollType

/**
 * The round or how it all ended, what the last act led to as [told], and what was rolled: the dice in their [lanes], or
 * their result alone.
 */
@Composable
internal fun Arena(
    course: Course,
    moment: Moment,
    told: String?,
    onFast: (Boolean) -> Unit,
    cardTumble: Tumble,
    lanes: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val ending = course.ending(moment)
    // While something is still to choose, what they keep is not settled.
    if (ending != null) {
        Outcome(course.now, ending, keeps = moment is Moment.Over)
    } else {
        Head(course, moment, onFast)
    }
    if (told != null) Told(told, course.cardDice(), cardTumble)
    if (course.showsDice(moment)) {
        if (course.fast) HitCounts(course) else lanes()
    }
}

/**
 * What the last card did, with the [dice] it had of its own, and what followed by itself. It stays until the next act,
 * for whoever looked away. While those dice tumble it says no more than that they were rolled.
 */
@Composable
internal fun Told(text: String, dice: CardDice?, tumble: Tumble) {
    val style = MaterialTheme.typography.bodyLarge
    val low = LocalLow.current
    val lie = dice == null || tumble.lies(dice)
    Text(
        if (dice == null || lie) text else "${dice.rolled}.",
        Modifier.semantics { if (lie) liveRegion = LiveRegionMode.Polite },
        // Where the height is short it leaves the dice what it can.
        autoSize = if (low) TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp) else null,
        maxLines = if (low) 2 else Int.MAX_VALUE,
        style = if (low) style.copy(lineHeight = 1.25.em) else style,
    )
    if (dice != null) CardDiceRow(dice, tumble)
}

/** At the end, also while something is still to choose there, only dice that ended it still count: those of a last round without a hit. */
internal fun Course.showsDice(moment: Moment): Boolean = moment is Moment.Rolling || now.ending == null ||
    Side.entries.mapNotNull(::salvo).run { isNotEmpty() && all { it.hits == 0 } }

@Composable
internal fun HitCounts(course: Course) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Side.entries.forEach { side ->
        val fight = course.now
        // Cannon and an ambush are rolled apart from the round, so its hits and theirs never stand side by side.
        val apart = (fight.salvos.lastOrNull()?.roll ?: fight.rollType).takeIf { it.isOptional }
        val salvo = fight.salvos.lastOrNull {
            it.side == side && if (apart == null) !it.roll.isOptional else it.roll == apart
        }
        val none = when (apart ?: fight.salvos.lastOrNull()?.roll ?: fight.rollType) {
            RollType.SpaceCannon -> fight.withoutCannonDice(side)

            RollType.Bombardment -> fight.withoutBombardment(side)

            RollType.Ambush -> fight.withoutAmbush(side)

            RollType.AntiFighterBarrage -> "no barrage".takeIf {
                fight.toRoll(side, RollType.AntiFighterBarrage).isEmpty()
            }

            else -> null
        }
        HitCount(side, salvo, none ?: "not rolled yet", course.changesToHits(side))
    }
}

@Composable
internal fun Head(course: Course, moment: Moment, onFast: (Boolean) -> Unit) =
    // Beside the ships, in a low window, large text has no width for one line.
    FlowRow(
        Modifier.fillMaxWidth(),
        Arrangement.SpaceBetween,
        Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Round(course, moment)
        Pace(course.fast, onFast)
    }

@Composable
private fun Round(course: Course, moment: Moment) = Column {
    val opening = course.opening(moment)
    Text(
        opening ?: "Round ${course.round(moment)}",
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.run { if (LocalLow.current) titleLarge else headlineMedium },
    )
    val step = when {
        opening != null -> "Before round 1"

        moment.isAssault -> ASSAULT_CANNON

        course.roll(moment) == RollType.Ambush -> "Ambush"

        course.roll(moment) == RollType.AntiFighterBarrage -> "Anti-fighter barrage"

        // Harrow, at the end of a round.
        course.roll(moment) == RollType.Bombardment -> "Bombardment"

        // The dice of the last round still lie there, and cards of its end can still be played.
        moment is Moment.Ready && course.now.isBetweenRounds -> "Not rolled yet"

        else -> null
    }
    if (step != null) Text(step, style = MaterialTheme.typography.bodyMedium)
    val leaves = course.now.retreating
    if (leaves != null) {
        Text(
            "${LocalDuelists.current.name(leaves)} retreats after ${if (opening != null) "round 1" else "this round"}",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Pace(fast: Boolean, onFast: (Boolean) -> Unit) = Box(Modifier.grouped()) {
    Segments(listOf(false, true), fast, { if (it) "Fast" else "Normal" }, onFast)
}

@Composable
private fun RowScope.HitCount(side: Side, salvo: Salvo?, none: String, changes: String?) = Surface(
    Modifier.weight(1f),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val round = salvo?.let {
        val hits = if (it.hits == 1) "hit" else "hits"
        when (it.roll) {
            RollType.AntiFighterBarrage -> "$hits in the barrage"
            RollType.SpaceCannon -> "$hits of the cannon"
            RollType.Bombardment -> "$hits of the bombardment"
            RollType.Ambush -> "$hits of the ambush"
            else -> "$hits in round ${it.round}"
        }
    } ?: none
    val duelists = LocalDuelists.current
    Column(
        Modifier.padding(if (LocalLow.current) 8.dp else 12.dp).clearAndSetSemantics {
            contentDescription =
                "${duelists.inFull(side)}: ${listOfNotNull(salvo?.hits, round).joinToString(" ")}" +
                changes?.let { ", $it" }.orEmpty()
            liveRegion = LiveRegionMode.Polite
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OfSide(side, duelists.name(side), MaterialTheme.typography.titleMedium)
        val type = MaterialTheme.typography
        val low = LocalLow.current
        Text("${salvo?.hits ?: "–"}", style = if (low) type.displaySmall else type.displayLarge)
        Text(round, style = MaterialTheme.typography.bodyMedium)
        if (changes != null) Text(changes, style = MaterialTheme.typography.bodyMedium)
    }
}

/** How it ended, and unless the ships say it themselves what each side [keeps]. */
@Composable
internal fun Outcome(fight: Fight, ending: Ending, keeps: Boolean = true) {
    val duelists = LocalDuelists.current
    val title = ending.said(duelists::name)
    val support = fight.aftermath(ending, keeps, duelists::name)
    val winner = (ending as? Ending.Won)?.side?.let(duelists::seat)
    StageTitle(title, support, mark = winner?.color)
}

private fun Fight.aftermath(ending: Ending, keeps: Boolean, name: (Side) -> String): String {
    val fight = this
    return listOfNotNull(
        when (ending) {
            Ending.Stalemate -> "The attacker has to retreat".takeIf { fight.field == Battlefield.Space }

            is Ending.NoCombat -> ending.standing?.let { "Only ${it.the} has ${fight.field.pieces(2)} left" }
                ?: if (fight.field == Battlefield.Space) "Nobody has ships left" else "No ground forces are left"

            else -> null
        },
    )
        .plus(fight.planet(ending))
        .plus(
            Side.entries.filter { keeps }.mapNotNull { side ->
                left(fight.squads(side) + fight.cargo(side))?.let { "${name(side)} keeps $it" }
            },
        )
        .plus(Side.entries.mapNotNull { fight.withoutRoom(it) })
        .plus(
            when {
                ending is Ending.NoCombat -> emptyList()

                fight.salvos.isEmpty() -> listOf("Over before anyone rolled")

                // Between two rounds the battle stands in the next one, which nobody has fought.
                else -> listOf("Over in round ${fight.salvos.last().round}")
            },
        )
        .joinToString("\n")
}

/** With what [name] calls a side. */
internal fun Ending.said(name: (Side) -> String = Side::label): String = when (this) {
    is Ending.Won -> "${name(side)} wins"
    is Ending.Retreated -> "${name(side)} retreats"
    Ending.BothGone -> "Nobody is left"
    is Ending.NoCombat -> "No combat took place"
    Ending.Draw -> "A draw"
    Ending.Stalemate -> "Neither side can hit"
}

/** What was removed for want of room, or that the players have to see to it. */
private fun Fight.withoutRoom(side: Side): String? {
    val removed = (squads(side) + cargo(side)).filter { it.removed > 0 }
    return when {
        removed.isNotEmpty() ->
            "${side.label} has no room for " + removed.joinToString { "${it.removed} ${it.card.name}" }

        side in holdsToCheck() -> side.toCheck()

        else -> null
    }
}

private fun left(squads: List<Squad>): String? = squads.filter { it.standing > 0 }
    .joinToString { squad ->
        "${squad.standing} ${squad.card.name}" + if (squad.damaged > 0) " (${squad.damaged} damaged)" else ""
    }
    .ifEmpty { null }
