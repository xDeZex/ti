package orrery.app.ui.combat

import orrery.catalog.UnitType
import orrery.combat.Cargo
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.playing
import orrery.combat.rolling
import orrery.combat.standing
import orrery.combat.taking
import orrery.testkit.CATALOG

// The commands of the players, for whoever's turn it is.

internal fun Fight.roll(): Fight = perform(rolling(step as FightStep.Roll))

internal fun Fight.take(losses: Losses): Fight = perform(taking(losses))

internal fun Fight.taking(losses: Losses) = taking(step as FightStep.TakeHits, losses)

internal fun Fight.announce(side: Side): Fight = perform(FightCommand.Announce(moment, side, leaves = true))

/** Rolls until something else is waited for. */
internal fun Fight.rollAll(): Fight = generateSequence(this) { it.roll() }.first {
    it.step !is FightStep.Roll ||
        it.round > round
}

/** Its ships have room for one of what they carry, and the dock for fighters only: three have to go. */
internal val crowded = Party(
    counts = mapOf(UnitType.Dreadnought to 1, UnitType.Fighter to 4),
    cargo = Cargo(infantry = 3, spaceDock = true),
)

/** The battle that this side has won as the attacker without a loss. */
internal fun Party.won(): Fight {
    val fight =
        checkNotNull(
            Matchup(attacker = this, defender = Party(counts = mapOf(UnitType.Cruiser to 1))).fight(CATALOG, 1),
        )
    val enemies = fight.standing(Side.Defender).map { it.id }.toSet()
    return fight.perform(fight.playing(Side.Attacker, Play.Destroy(Side.Defender, enemies)))
}
