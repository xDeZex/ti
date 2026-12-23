package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Side

// The commands of the players, for whoever's turn it is.

internal fun Fight.roll(): Fight = perform(rolling(step as FightStep.Roll))

internal fun Fight.take(losses: Losses): Fight = perform(taking(losses))

internal fun Fight.taking(losses: Losses) = taking(step as FightStep.TakeHits, losses)

internal fun Fight.announce(side: Side): Fight = perform(FightCommand.Announce(round, side, leaves = true))

/** Rolls until something else is waited for. */
internal fun Fight.rollAll(): Fight = generateSequence(this) { it.roll() }.first {
    it.step !is FightStep.Roll ||
        it.round > round
}
