package orrery.combat

import kotlin.random.Random
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.Catalog
import orrery.catalog.CombatWindow
import orrery.catalog.Dice
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

private const val FACES = 10

@Serializable
enum class ShipState { Whole, Damaged, Lost }

/** One ship of a [Fight]. What happens to it, happens to it alone. [id] is its own within its side. */
@Serializable
data class Ship(val id: Int, val state: ShipState = ShipState.Whole)

/** The ships of one kind on one side of a [Fight], the lost ones too. */
@Serializable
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

    /** What is left when its ships among the [losses] have sustained or are gone. */
    fun after(losses: Losses): Squad = copy(
        ships = ships.map {
            when (it.id) {
                in losses.destroyed -> it.copy(state = ShipState.Lost)
                in losses.sustained -> it.copy(state = ShipState.Damaged)
                else -> it
            }
        },
    )
}

/**
 * How the owner of a side takes its hits, by [Ship.id]. A ship in both sustains one hit and is lost to another.
 */
@Serializable
data class Losses(val sustained: Set<Int> = emptySet(), val destroyed: Set<Int> = emptySet()) {
    val hits: Int get() = sustained.size + destroyed.size
}

/** One die on the table. It hits when [face] is at least [needs], which has the modifiers in it already. */
@Serializable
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
@Serializable
data class Salvo(val round: Int, val side: Side, val dice: List<RolledDie>) {
    val hits: Int get() = dice.count { it.hits }
}

/** What a fight waits for. New kinds of step (space cannon, barrage) join the queue in [Fight.steps]. */
@Serializable
sealed interface FightStep {
    /** [side] rolls for its ships. */
    @Serializable
    @SerialName("roll")
    data class Roll(val side: Side) : FightStep

    /** The owner of [side]'s ships says which of them take the [hits]. */
    @Serializable
    @SerialName("takeHits")
    data class TakeHits(val side: Side, val hits: Int) : FightStep

    /**
     * A moment at which a card may be played. It is never waited for, since nobody can know who holds what: it joins
     * [Fight.open] when the battle comes to it.
     */
    @Serializable
    @SerialName("window")
    data class Window(val window: CombatWindow) : FightStep
}

@Serializable
sealed interface Ending {
    @Serializable
    @SerialName("won")
    data class Won(val side: Side) : Ending

    @Serializable
    @SerialName("retreated")
    data class Retreated(val side: Side) : Ending

    @Serializable
    @SerialName("bothGone")
    data object BothGone : Ending

    /** Neither side can ever hit. */
    @Serializable
    @SerialName("stalemate")
    data object Stalemate : Ending
}

/**
 * A space battle on the table, one step at a time. It is plain data, dice included, and changes only by [perform]: the
 * same commands on the same start give the same battle on every device. The dice come from [seed], which is part of
 * the state, so taking a step back never buys a better roll.
 */
@Serializable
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
    /** The moments for a card since the last roll or loss. They close by themselves with the next one. */
    val open: List<CombatWindow> = emptyList(),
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

    /** The state after [command]; the same state when it does not fit, such as one that comes too late. */
    fun perform(command: FightCommand): Fight = when {
        command.round != round || ending != null -> this

        else -> when (command) {
            is FightCommand.Announce -> when {
                command.leaves -> announce(command.side)
                retreating == command.side -> announce(null)
                else -> this
            }

            is FightCommand.Roll -> if (step == FightStep.Roll(command.side)) roll() else this

            is FightCommand.Take -> if ((step as? FightStep.TakeHits)?.side ==
                command.side
            ) {
                take(command.losses)
            } else {
                this
            }
        }
    }

    /** [side] will leave after this round; null takes it back. Changes nothing once the round has begun. */
    internal fun announce(side: Side?): Fight {
        // The defender goes first and bars the attacker.
        val barred = side == Side.Attacker && retreating == Side.Defender
        return if (canAnnounce && !barred) copy(retreating = side) else this
    }

    /** The [FightStep.Roll] that is due; changes nothing at another step. */
    internal fun roll(): Fight {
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
        return copy(
            seed = random.nextLong(),
            steps = steps.drop(1),
            salvos = salvos + Salvo(round, side, rolled),
            open = emptyList(),
        ).proceed()
    }

    /** The window that is due opens, and the battle goes on. */
    private fun openWindow(window: CombatWindow): Fight {
        val rest = steps.drop(1)
        return copy(
            steps = if (window == CombatWindow.AfterSpaceRoll) assignments() + rest else rest,
            open = open + window,
        ).proceed()
    }

    /** The steps that hand this round's hits to their owners, the attacker's first. */
    private fun assignments(): List<FightStep> = Side.entries.mapNotNull { side ->
        val hits = minOf(salvo(side.enemy)?.hits ?: 0, squads(side).sumOf { it.room })
        if (hits > 0) FightStep.TakeHits(side, hits) else null
    }

    /** The answer that spares the most: the best ships sustain, then the loss order of the odds. Only ever offered. */
    fun suggestion(): Losses {
        val due = step as? FightStep.TakeHits ?: return Losses()
        val cheapestFirst = squads(due.side).sortedWith(compareBy(lossOrder) { it.card })
        val sustained = cheapestFirst.asReversed().filter { it.card.abilities.sustainDamage }
            .flatMap { it.ships.filter { ship -> ship.state == ShipState.Whole } }
            .take(due.hits).map { it.id }.toSet()
        // Every ship that can sustain has done so before any is lost, so within a kind it is all one which goes.
        val destroyed = cheapestFirst.flatMap { it.ships }.filter { it.state != ShipState.Lost }
            .take(due.hits - sustained.size).map { it.id }.toSet()
        return Losses(sustained, destroyed)
    }

    /** Whether [losses] is a full answer to the [FightStep.TakeHits] that is due. Nobody has to sustain. */
    fun accepts(losses: Losses): Boolean {
        val due = step as? FightStep.TakeHits ?: return false
        val squads = squads(due.side)
        val standing = squads.flatMap { it.ships }.filter { it.state != ShipState.Lost }.map { it.id }.toSet()
        val able = squads.filter { it.card.abilities.sustainDamage }.flatMap { it.ships }
            .filter { it.state == ShipState.Whole }.map { it.id }.toSet()
        // Hits are left over when every ship is lost without sustaining all it could.
        val all = losses.hits == due.hits || (losses.hits < due.hits && losses.destroyed == standing)
        return all && standing.containsAll(losses.destroyed) && able.containsAll(losses.sustained)
    }

    /** Changes nothing unless it [accepts] them. */
    internal fun take(losses: Losses): Fight {
        if (!accepts(losses)) return this
        val side = (step as FightStep.TakeHits).side
        val after = squads(side).map { it.after(losses) }
        val next = if (side == Side.Attacker) copy(attacker = after) else copy(defender = after)
        val answers = listOfNotNull(
            CombatWindow.AfterSustain.takeIf { losses.sustained.isNotEmpty() },
            CombatWindow.AfterShipDestroyed.takeIf { losses.destroyed.isNotEmpty() },
        )
        return next.copy(steps = answers.map(FightStep::Window) + steps.drop(1), open = emptyList()).proceed()
    }

    /** Goes on to the next step that is waited for, and ends the round once none is left of it. */
    private fun proceed(): Fight {
        val next = step
        if (next is FightStep.Window) return openWindow(next.window)
        if (next != null) return this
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
            copy(
                steps = listOf(
                    FightStep.Window(
                        if (round ==
                            1
                        ) {
                            CombatWindow.StartOfSpaceCombat
                        } else {
                            CombatWindow.StartOfSpaceRound
                        },
                    ),
                    FightStep.Window(CombatWindow.AnnounceRetreats),
                    FightStep.Window(CombatWindow.BeforeSpaceRoll),
                    FightStep.Roll(Side.Attacker),
                    FightStep.Roll(Side.Defender),
                    FightStep.Window(CombatWindow.AfterSpaceRoll),
                    FightStep.Window(CombatWindow.EndOfSpaceRound),
                ),
            ).proceed()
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
