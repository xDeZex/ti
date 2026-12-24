package orrery.app.ui.combat

import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Aftermath
import orrery.combat.Battlefield
import orrery.combat.Fight
import orrery.combat.FightAdvice
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.PlayedCard
import orrery.combat.Reply
import orrery.combat.Rollers
import orrery.combat.Ship
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.answeringHits
import orrery.combat.cancelled
import orrery.combat.changeable

// What was played and what came of it, in words.

internal val Side.enemy get() = Side.entries.first { it != this }

/** As it stands within a sentence. */
internal val Side.the get() = "the ${label.lowercase()}"

/** The last act of a battle, when that was a [command]: the battle stood at [before], and is [now] here. */
internal class Played(private val before: Fight, private val now: Fight, private val card: PlayedCard) {
    val play: Play get() = card.play

    /** What was rolled for it alone. */
    val cardDice: CardDice? get() = now.cardDice(now.plays.lastIndex)

    /** The side whose dice it was about. */
    val dice: Side?
        get() = when (play) {
            is Play.Bonus, is Play.Reroll, is Play.ChangeDie, is Play.ExtraDie -> play.on
            else -> null
        }

    /** What it did, and where that leaves the battle when it is not where it was. */
    fun told(): String =
        (listOf((cardDice?.told ?: before.told(play)).by(card.card)) + consequences()).joinToString(" ") {
            "$it."
        }

    private fun consequences(): List<String> {
        val back = now.round < before.round
        val revived = before.ending != null && now.ending == null
        val due = now.steps.filterIsInstance<FightStep.TakeHits>().associate { it.side to it.hits }
        val place = when {
            back -> "Back to round ${now.round}"
            revived && due.isEmpty() -> "The battle goes on with round ${now.round}"
            revived -> "The battle is not over"
            else -> null
        }
        val owners = Side.entries.mapNotNull { side ->
            val hits = due[side]
            val reopened = before.answers(side) > now.answers(side)
            when {
                hits == null -> "${side.label} takes no hits after all".takeIf { reopened && play !is Play.DirectHit }
                reopened -> "${side.label} chooses anew which ${now.field.pieces(2)} take ${hitsText(hits)}"
                back || revived -> "${side.label} has ${hitsText(hits)} to take"
                else -> null
            }
        }
        return listOfNotNull(place) + owners
    }

    /** How often the owner of [side] has answered, so that it still counts. */
    private fun Fight.answers(side: Side) =
        exchange.replies.count { it is Reply.Took && it.side == side && !it.directHit }
}

/** The last act in the few words of the undo bar; null where there is none. */
internal fun Course.lastStep(): String? = when (val last = lastAct) {
    null -> null
    is CourseAct.StartOver -> "Started over"
    is CourseAct.Commands -> said(last.commands)
}

private fun Course.said(commands: List<FightCommand>): String = when (val first = commands.first()) {
    is FightCommand.Roll -> {
        val sides = commands.filterIsInstance<FightCommand.Roll>().map { it.side }.distinct()
        sides.singleOrNull()?.let { "${it.label} rolled" } ?: "Both sides rolled"
    }

    is FightCommand.Take -> "${first.side.label} took hits"

    is FightCommand.Choose -> "${first.side.label} chose ${now.field.pieces(2)}"

    is FightCommand.Announce -> commands.filterIsInstance<FightCommand.Announce>().firstOrNull { it.leaves }
        ?.let { "${it.side.label} announced a retreat" } ?: "Retreat called off"

    is FightCommand.Play -> "${first.side.label} " + when {
        first.play !is Play.HoldFire -> "played ${first.card ?: "a card"}"
        stepBack().now.rollType == RollType.Ambush -> "made no ambush"
        stepBack().now.rollType == RollType.Bombardment -> "did not bombard"
        else -> "held fire"
    }

    is FightCommand.Name -> "Card named"
}

/** What the last act led to: a card and what came of it, and what followed by itself. */
internal fun Course.told(): String? =
    (listOfNotNull(played()?.told()) + beforeNames().followed().map { "$it." }).joinToString(" ").ifEmpty { null }

/** What the last act brought about without anyone's word. In fast mode one act goes through many states. */
private fun Course.followed(): List<String> {
    val states = lastStates()
    return if (states.size == 1) {
        states.single().following()
    } else {
        states.zipWithNext { before, after ->
            val known = if (before.exchange.firstSalvo == after.exchange.firstSalvo) before.following() else emptyList()
            after.following() - known.toSet()
        }.flatten()
    }
}

/** All that has followed the dice on the table by itself. */
private fun Fight.following(): List<String> {
    // One that found no ship is no news.
    val replies = exchange.replies.filterIsInstance<Reply.Followed>().filter { it.ships.isNotEmpty() }
    return onTheGround() + fired() + Side.entries.flatMap(::barrageOn) +
        replies.mapNotNull { reply ->
            val ships = named(reply.side, reply.ships)
            when (reply.effect) {
                Aftermath.Repair -> "${reply.side.label} repairs $ships"

                Aftermath.Assault -> "${reply.side.label} loses $ships to $ASSAULT_CANNON"

                Aftermath.SelfRepair -> "$ships of ${reply.side.the} repairs itself"

                // The last stands with how it ended.
                Aftermath.Barrage, Aftermath.Raid, Aftermath.Explosion, Aftermath.Capacity -> null
            }
        } +
        listOfNotNull(
            "The ship that was lost takes every other ship with it"
                .takeIf { replies.any { it.effect == Aftermath.Explosion } },
            (step as? FightStep.Choose)?.takeIf { it.effect == Aftermath.Assault }?.let {
                "${it.on.enemy.the.capital()}'s $ASSAULT_CANNON takes one ship of ${it.on.the}, but no fighter"
            },
        )
}

/** What the barrage against [side] came to, once it has: its fighters go first, and hits that find no ship are lost. */
private fun Fight.barrageOn(side: Side): List<String> {
    val salvo = changeable(side.enemy)?.takeIf { it.roll == RollType.AntiFighterBarrage } ?: return emptyList()
    val pending = steps.any {
        (it is FightStep.Roll && it.roll == RollType.AntiFighterBarrage) ||
            (it is FightStep.Settle && it.effect == Aftermath.Barrage)
    }
    if (pending) return emptyList()
    val hits = exchange.replies.filterIsInstance<Reply.Played>().filter { it.side == side }.map { it.play }
        .filterIsInstance<Play.CancelHits>().fold(salvo.hits) { left, play -> maxOf(left - play.hits, 0) }

    fun gone(effect: Aftermath) = exchange.replies.filterIsInstance<Reply.Followed>()
        .filter { it.side == side && it.effect == effect }.flatMap { it.ships }.toSet()
    val fighters = gone(Aftermath.Barrage)
    val damaged = gone(Aftermath.Raid)
    val left = hits - fighters.size - damaged.size
    val raids = steps.any { it is FightStep.Choose && it.effect == Aftermath.Raid && it.on == side }
    return listOfNotNull(
        when {
            hits == 0 -> "${side.enemy.the.capital()}'s barrage does not hit"
            fighters.isEmpty() -> "${side.enemy.the.capital()}'s barrage finds no fighter"
            else -> "${side.label} loses ${fightersText(fighters.size)} to the barrage"
        },
        "The barrage damages ${named(side, damaged)} of ${side.the}".takeIf { damaged.isNotEmpty() },
        when {
            left <= 0 || raids -> null
            left == hits -> if (hits == 1) "Its hit is lost" else "Its $hits hits are lost"
            left == 1 -> "The hit left over is lost"
            else -> "The $left hits left over are lost"
        },
    )
}

private fun fightersText(count: Int) = if (count == 1) "1 fighter" else "$count fighters"

/** The dice of the last act, where that was a card that has some of its own. */
internal fun Course.cardDice(): CardDice? = played()?.cardDice

internal fun Course.played(): Played? {
    val led = beforeNames()
    if (!led.canStepBack) return null
    val before = led.stepBack().now
    val card = now.plays.lastOrNull()?.takeIf { now.plays.size == before.plays.size + 1 } ?: return null
    return Played(before, now, card)
}

/** With the name of the [card], where it has one and does not say it anyway. */
private fun String.by(card: String?) = if (card == null || startsWith(card)) this else "$card: $this"

/** A card that was played, and what it did in words. */
internal class Logged(val place: Int, val card: PlayedCard, val text: String, val stage: String)

/** That a side held its fire or made no ambush was no card. */
internal val PlayedCard.isCard: Boolean get() = play !is Play.HoldFire

/** Every card of the battle, in order. */
internal fun Course.logged(): List<Logged> {
    // Each in the last state that has not had it: the battle may have been started over, or be known only from later on.
    val before = states().associateBy { it.plays.size }
    return now.plays.mapIndexed { at, card ->
        val stage = before[at]?.let { it.opening(it.rollType) } ?: "Round ${card.round}"
        Logged(at, card, now.cardDice(at)?.listed ?: (before[at] ?: now).told(card.play), stage)
    }.filter { it.card.isCard }
}

/** What [play] does to this battle, which has not had it yet. */
internal fun Fight.told(play: Play): String {
    val on = play.on
    return when (play) {
        is Play.Bonus -> {
            val isOnce = RollType.Combat !in play.rolls
            val rolls = play.rolls.first().rolls()
            val whom = when (val ships = play.ships) {
                Rollers.All -> "${on.the}'s $rolls"
                is Rollers.OfType -> "${on.the}'s ${ships.unit.within} $rolls"
                is Rollers.One -> "the $rolls of ${named(on, setOf(ships.ship))}"
            }
            "${signed(play.amount)} on $whom" + when {
                isOnce -> ""
                play.wholeBattle -> " in every round from now on"
                else -> " in round $round"
            }
        }

        is Play.Reroll -> "${on.label} rolls ${dice(play.dice.size)} again"

        is Play.ChangeDie -> "${signed(play.amount)} on one die of ${on.the}"

        is Play.ExtraDie -> "One die more for ${named(on, setOf(play.ship))}"

        is Play.CancelHits -> "${hitsText(play.hits)} on ${on.the} cancelled"

        is Play.AddHits -> "${hitsText(play.hits)} more on ${on.the}"

        is Play.DirectHit -> "$DIRECT_HIT: ${on.the} loses ${named(on, setOf(play.ship))}"

        is Play.Destroy -> "${on.label} loses ${named(on, play.ships)}"

        is Play.Damage -> "${named(on, play.ships)} of ${on.the} damaged"

        is Play.Repair -> "${named(on, play.ships)} of ${on.the} repaired"

        is Play.Add -> "${play.count} ${play.card.name} more for ${on.the}"

        is Play.Remove -> "${named(on, play.ships)} of ${on.the} removed"

        is Play.Retreat -> if (play.leaves) "${on.label} has to retreat" else "${on.the} cannot retreat".capital()

        is Play.FreeRoll -> "${on.label} rolls ${dice(play.dice)} for a card"

        is Play.HoldFire -> "${on.label} " + when (rollType) {
            RollType.Ambush -> "makes no ambush"
            RollType.Bombardment -> "does not bombard"
            else -> "holds its fire"
        }

        is Play.Draw -> "The battle ends as a draw"
    }
}

/** The rolls of this kind, as they stand within a sentence. */
internal fun RollType.rolls(): String = when (this) {
    RollType.AntiFighterBarrage -> "barrage rolls"
    RollType.SpaceCannon -> "cannon rolls"
    RollType.Bombardment -> "bombardment rolls"
    else -> "rolls"
}

/** As it stands within a sentence; "PDS" stays as it is. */
internal val UnitType.within get() = if (this == UnitType.Pds) label else label.lowercase()

internal fun String.capital() = replaceFirstChar { it.uppercase() }

internal fun signed(amount: Int) = if (amount < 0) "−${-amount}" else "+$amount"

private fun Fight.named(side: Side, ships: Set<Int>): String = squads(side).flatMap { squad ->
    squad.ships.filter { it.id in ships }.map(squad::nameOf)
}.joinToString().ifEmpty { "${field.pieces(2)} that are gone" }

/** Its number has a sign of its own, since a card's name can end in one: "Dreadnought I #2". */
internal fun Squad.nameOf(ship: Ship): String =
    if (ships.size == 1) card.name else "${card.name} #${ships.indexOfFirst { it.id == ship.id } + 1}"

/** What was done to the hits that [side] rolled, once its dice were counted: "2 cancelled, 1 added". */
internal fun Fight.changesToHits(side: Side): String? {
    val salvo = changeable(side) ?: return null
    val onHits = exchange.replies.filterIsInstance<Reply.Played>().map { it.play }.filterIsInstance<Play.AddHits>()
    // The replies know no round, but the same plays do.
    val rounds = plays.filter { it.play is Play.AddHits }.takeLast(onHits.size).map { it.round }
    // Hits that came once the round was over are none of these dice, unless the battle went back to them.
    val added = onHits.zip(rounds).filter { (play, on) ->
        play.on == side.enemy && (on <= salvo.round || round <= salvo.round)
    }.sumOf { (play) -> play.hits } + if (salvo.roll == RollType.Combat) answeringHits(side.enemy) else 0
    // Also by a card that was chosen beforehand and that nobody plays.
    val cancelled = minOf(cancelled(side.enemy), salvo.hits + added)
    return listOfNotNull(
        "$cancelled cancelled".takeIf { cancelled > 0 },
        "$added added".takeIf { added > 0 },
        "doubled".takeIf { salvo.times == 2 && salvo.hits > 0 },
    ).joinToString().ifEmpty { null }
}

internal fun FightAdvice.text(field: Battlefield): String {
    val piece = field.pieces(1)
    return when (this) {
        FightAdvice.FighterTakesShipHit -> "These hits are for other ships than fighters first."
        FightAdvice.SustainsAgain -> "A $piece sustains only once in a round."
        FightAdvice.SustainForbidden -> "An enemy $piece keeps these ${field.pieces(2)} from sustaining."
        FightAdvice.ImmuneToDirectHit -> "Direct Hit cannot destroy this ship."
        FightAdvice.RetreatBlocked -> "This retreat was stopped for the round."
    }
}

/** The ships of [side] that are left, by kind. */
internal fun Fight.standingSquads(side: Side): List<Squad> = squads(side).filter { squad -> squad.standing > 0 }
