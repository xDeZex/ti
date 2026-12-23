package orrery.combat

import orrery.catalog.Catalog
import orrery.catalog.UnitProfile

/** The ships of one kind on one side of a [Fight]. */
data class Squad(val card: UnitProfile, val whole: Int, val damaged: Int = 0, val lost: Int = 0) {
    val standing: Int get() = whole + damaged

    /** The most hits it can take before nothing of it is left. */
    val room: Int get() = TODO()

    /** After [hits]: whole ships sustain first, as long as they can, then ships are lost, damaged ones first. */
    fun taking(hits: Int): Squad = TODO()
}

/** One die on the table. It hits when [face] is at least [needs], which has the modifiers in it already. */
data class RolledDie(val card: UnitProfile, val face: Int, val needs: Int, /** The miss it replaces. */ val rerolled: Int? = null) {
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
    fun dice(side: Side): List<Pair<UnitProfile, Int>> = TODO()

    /** Retreats are announced before the first roll of a round. */
    val canAnnounce: Boolean get() = TODO()

    /** [side] will leave after this round; null takes it back. Changes nothing once the round has begun. */
    fun announce(side: Side?): Fight = TODO()

    /** The [FightStep.Roll] that is due; changes nothing at another step. */
    fun roll(): Fight = TODO()

    /** Hits by kind of ship that spare the most: sustain first, then the loss order of the odds. */
    fun suggestion(): Map<UnitProfile, Int> = TODO()

    /** Whether [hits] is a full answer to the [FightStep.TakeHits] that is due. */
    fun accepts(hits: Map<UnitProfile, Int>): Boolean = TODO()

    /** Changes nothing unless it [accepts] them. */
    fun take(hits: Map<UnitProfile, Int>): Fight = TODO()

    /** To the end, with every hit taken as suggested. */
    fun playOut(): Fight = TODO()
}

/** Null until this is a space battle with a ship on each side. */
fun Matchup.fight(catalog: Catalog, seed: Long): Fight? = TODO()

/** What this battle has that [Fight] leaves out: names of abilities, modifiers and unit texts, each once. */
fun Catalog.notPlayed(matchup: Matchup): List<String> = TODO()
