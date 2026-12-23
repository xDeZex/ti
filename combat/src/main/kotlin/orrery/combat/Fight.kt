package orrery.combat

import kotlin.random.Random
import orrery.catalog.Catalog
import orrery.catalog.Dice
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

private const val FACES = 10

enum class ShipState { Whole, Damaged, Lost }

/** One ship of a [Fight]. What happens to it, happens to it alone. [id] is its own within its side. */
data class Ship(val id: Int, val state: ShipState = ShipState.Whole)

/** The ships of one kind on one side of a [Fight], the lost ones too. */
data class Squad(val card: UnitProfile, val ships: List<Ship>) {
    val whole: Int get() = count(ShipState.Whole)
    val damaged: Int get() = count(ShipState.Damaged)
    val lost: Int get() = count(ShipState.Lost)
    val standing: Int get() = whole + damaged

    /** The most hits it can take before nothing of it is left. */
    val room: Int get() = standing + sustains

    /** The whole ships that can still sustain a hit. */
    internal val sustains: Int get() = if (card.abilities.sustainDamage) whole else 0

    private fun count(state: ShipState) = ships.count { it.state == state }

    /** After [hits]: whole ships sustain first, as long as they can, then ships are lost, damaged ones first. */
    fun taking(hits: Int): Squad {
        val sustained = minOf(hits, sustains)
        val destroyed = minOf(hits - sustained, standing)
        val hurt = turning(sustained, ShipState.Whole, ShipState.Damaged)
        val damagedLost = minOf(destroyed, hurt.damaged)
        return hurt.turning(damagedLost, ShipState.Damaged, ShipState.Lost)
            .turning(destroyed - damagedLost, ShipState.Whole, ShipState.Lost)
    }

    /** The first [count] ships that are [from] become [to]. */
    private fun turning(count: Int, from: ShipState, to: ShipState): Squad {
        val turned = ships.filter { it.state == from }.take(count).map { it.id }.toSet()
        return copy(ships = ships.map { if (it.id in turned) it.copy(state = to) else it })
    }
}

/** One die on the table. It hits when [face] is at least [needs], which has the modifiers in it already. */
data class RolledDie(
    val card: UnitProfile,
    val face: Int,
    val needs: Int,
    /** The miss it replaces. */
    val rerolled: Int? = null,
) {
    val hits: Boolean get() = face >= needs
}

/** What [side] rolled in [round]. */
data class Salvo(val round: Int, val side: Side, val dice: List<RolledDie>) {
    val hits: Int get() = dice.count { it.hits }
}

/** What a fight waits for. New kinds of step (space cannon, barrage) join the queue in [Fight.steps]. */
sealed interface FightStep {
    /** [side] rolls for its ships. */
    data class Roll(val side: Side) : FightStep

    /** The owner of [side]'s ships says which of them take the [hits]. */
    data class TakeHits(val side: Side, val hits: Int) : FightStep
}

sealed interface Ending {
    data class Won(val side: Side) : Ending

    data class Retreated(val side: Side) : Ending

    data object BothGone : Ending

    /** Neither side can ever hit. */
    data object Stalemate : Ending
}

/**
 * A space battle on the table, one step at a time. Every act gives the next state. The dice come from [seed], which is
 * part of the state: the same state always rolls the same, so taking a step back never buys a better roll.
 */
data class Fight(
    val matchup: Matchup,
    val attacker: List<Squad>,
    val defender: List<Squad>,
    val seed: Long,
    val round: Int = 1,
    /** What is still to come of this round; the first is what is waited for. Empty only when the fight is over. */
    val steps: List<FightStep> = emptyList(),
    /** Who leaves when this round is over. */
    val retreating: Side? = null,
    val salvos: List<Salvo> = emptyList(),
    val ending: Ending? = null,
) {
    val step: FightStep? get() = steps.firstOrNull()

    fun squads(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender

    /** What [side] has rolled in this round, or null while it has not. */
    fun salvo(side: Side): Salvo? = salvos.lastOrNull { it.round == round && it.side == side }

    /** The dice [side] would roll now, one entry for each: what it needs, by ship. */
    fun dice(side: Side): List<Pair<UnitProfile, Int>> {
        val bonus = matchup.party(side).bonus
        val nonFighters = squads(side.enemy).filter { it.card.type != UnitType.Fighter }.sumOf { it.standing }
        return squads(side).flatMap { squad ->
            val roll = squad.card.combat ?: return@flatMap emptyList()
            val each = when (val dice = roll.dice) {
                is Dice.Fixed -> dice.count
                Dice.PerOpponentNonFighterShip -> nonFighters
            }
            List(squad.standing * each) { squad.card to roll.hitsOn - bonus }
        }
    }

    /** Retreats are announced before the first roll of a round. */
    val canAnnounce: Boolean get() = ending == null && salvos.none { it.round == round }

    /** [side] will leave after this round; null takes it back. Changes nothing once the round has begun. */
    fun announce(side: Side?): Fight {
        // The defender goes first and bars the attacker.
        val barred = side == Side.Attacker && retreating == Side.Defender
        return if (canAnnounce && !barred) copy(retreating = side) else this
    }

    /** The [FightStep.Roll] that is due; changes nothing at another step. */
    fun roll(): Fight {
        val side = (step as? FightStep.Roll)?.side ?: return this
        val random = Random(seed)
        fun face() = random.nextInt(1, FACES + 1)
        val reroll = matchup.party(side).reroll
        val rolled = dice(side).map { (card, needs) ->
            val first = face()
            if (reroll && first < needs) {
                RolledDie(card, face(), needs, rerolled = first)
            } else {
                RolledDie(card, first, needs)
            }
        }
        val after = copy(seed = random.nextLong(), steps = steps.drop(1), salvos = salvos + Salvo(round, side, rolled))
        // Hits are assigned once every roll of the round is made.
        val allRolled = after.steps.none { it is FightStep.Roll }
        return if (allRolled) after.copy(steps = after.steps + after.assignments()).proceed() else after
    }

    /** The steps that hand this round's hits to their owners, the attacker's first. */
    private fun assignments(): List<FightStep> = Side.entries.mapNotNull { side ->
        val hits = minOf(salvo(side.enemy)?.hits ?: 0, squads(side).sumOf { it.room })
        if (hits > 0) FightStep.TakeHits(side, hits) else null
    }

    /** Hits by kind of ship that spare the most: sustain first, then the loss order of the odds. */
    fun suggestion(): Map<UnitProfile, Int> {
        val due = step as? FightStep.TakeHits ?: return emptyMap()
        val cheapestFirst = squads(due.side).sortedWith(compareBy(lossOrder) { it.card })
        val answer = mutableMapOf<UnitProfile, Int>()
        var left = due.hits
        fun give(squad: Squad, most: Int) {
            val given = minOf(left, most)
            if (given > 0) answer.merge(squad.card, given, Int::plus)
            left -= given
        }
        cheapestFirst.asReversed().forEach { give(it, it.sustains) }
        cheapestFirst.forEach { give(it, it.standing) }
        return answer
    }

    /** Whether [hits] is a full answer to the [FightStep.TakeHits] that is due. */
    fun accepts(hits: Map<UnitProfile, Int>): Boolean {
        val due = step as? FightStep.TakeHits ?: return false
        val rooms = squads(due.side).associate { it.card to it.room }
        return hits.all { (card, count) -> card in rooms && count in 0..rooms.getValue(card) } &&
            hits.values.sum() == due.hits
    }

    /** Changes nothing unless it [accepts] them. */
    fun take(hits: Map<UnitProfile, Int>): Fight {
        if (!accepts(hits)) return this
        val side = (step as FightStep.TakeHits).side
        val after = squads(side).map { it.taking(hits[it.card] ?: 0) }
        val next = if (side == Side.Attacker) copy(attacker = after) else copy(defender = after)
        return next.copy(steps = steps.drop(1)).proceed()
    }

    /** To the end, with every hit taken as suggested. */
    fun playOut(): Fight {
        var now = this
        while (now.ending == null) {
            now = when (now.step) {
                is FightStep.Roll -> now.roll()
                is FightStep.TakeHits -> now.take(now.suggestion())
                null -> error("a fight that goes on has a step")
            }
        }
        return now
    }

    /** Ends the round once no step is left of it. */
    private fun proceed(): Fight {
        if (steps.isNotEmpty()) return this
        val standing = Side.entries.filter { side -> squads(side).any { it.standing > 0 } }
        val leaver = retreating
        return when {
            standing.isEmpty() -> copy(ending = Ending.BothGone)
            standing.size == 1 -> copy(ending = Ending.Won(standing.single()))
            leaver != null -> copy(ending = Ending.Retreated(leaver))
            else -> copy(round = round + 1, retreating = null).begin()
        }
    }

    /** Queues the steps of a round, unless no die could ever hit. */
    internal fun begin(): Fight {
        val harmless = Side.entries.all { side -> dice(side).none { (_, needs) -> needs <= FACES } }
        return if (harmless) {
            copy(ending = Ending.Stalemate)
        } else {
            copy(steps = listOf(FightStep.Roll(Side.Attacker), FightStep.Roll(Side.Defender)))
        }
    }
}

private val Side.enemy get() = if (this == Side.Attacker) Side.Defender else Side.Attacker

/** The units put on [side], as the cards they are played with. */
private fun Catalog.cards(matchup: Matchup, side: Side): Map<UnitProfile, Int> {
    val party = matchup.party(side)
    return party.counts.entries.filter { it.value > 0 }.sortedBy { it.key }.mapNotNull { (type, count) ->
        card(party, type, matchup.field)?.let { it to count }
    }.toMap()
}

/** Null until this is a space battle with a ship on each side. */
fun Matchup.fight(catalog: Catalog, seed: Long): Fight? {
    if (field != Battlefield.Space) return null
    fun squads(side: Side): List<Squad> {
        val cards = catalog.cards(this, side).filterKeys { it.isShip }.toList()
            .sortedWith(compareBy(lossOrder.reversed()) { it.first })
        var next = 0
        return cards.map { (card, count) -> Squad(card, List(count) { Ship(next++) }) }
    }
    val attackers = squads(Side.Attacker)
    val defenders = squads(Side.Defender)
    if (attackers.isEmpty() || defenders.isEmpty()) return null
    return Fight(this, attackers, defenders, seed).begin()
}

/** What this battle has that [Fight] leaves out: names of abilities, modifiers and unit texts, each once. */
fun Catalog.notPlayed(matchup: Matchup): List<String> {
    val cards = Side.entries.associateWith { cards(matchup, it).keys }
    val all = cards.values.flatten()
    val abilities = listOfNotNull(
        "Space cannon".takeIf { all.any { it.abilities.spaceCannon != null } },
        "Anti-fighter barrage".takeIf { all.any { it.abilities.antiFighterBarrage != null } },
    )
    val chosen = Side.entries.flatMap { side ->
        val party = matchup.party(side)
        choices(matchup.field, side, party.faction).filter { it.id in party.modifiers }
    }
    val passive = Side.entries.flatMap { passives(matchup.field, it, matchup.party(it).faction) }
    val texts = all.flatMap { textModifiers(it, matchup.field) }
    return (abilities + (chosen + passive + texts).map { it.name }).distinct()
}
