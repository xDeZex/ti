package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Side

// The commands of the players, for whoever's turn it is.

internal fun Fight.roll(): Fight = (step as FightStep.Roll).let { perform(FightCommand.Roll(round, it.side, it.roll)) }

internal fun Fight.take(losses: Losses): Fight = perform(taking(losses))

internal fun Fight.taking(losses: Losses) =
    FightCommand.Take(round, (step as FightStep.TakeHits).side, losses, plays.size)

internal fun Fight.announce(side: Side): Fight = perform(FightCommand.Announce(round, side, leaves = true))
