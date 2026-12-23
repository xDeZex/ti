package orrery.combat

import kotlin.random.Random
import kotlinx.serialization.Serializable
import orrery.catalog.CombatWindow
import orrery.catalog.Dice
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

private const val FACES = 10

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
