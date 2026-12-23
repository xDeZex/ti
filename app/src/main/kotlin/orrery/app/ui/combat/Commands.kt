package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Play
import orrery.combat.Side

// What the players do to the battle as they see it. Every command of the screen is made here, since each has to name the
// moment it was meant for.

internal fun Fight.rolling(due: FightStep.Roll) = FightCommand.Roll(round, due.side, due.roll)

internal fun Fight.taking(due: FightStep.TakeHits, losses: Losses) =
    FightCommand.Take(round, due.side, losses, plays.size)

internal fun Fight.choosing(due: FightStep.Choose, ships: Set<Int>) =
    FightCommand.Choose(round, due.side, ships, plays.size)

internal fun Fight.playing(by: Side, play: Play) = FightCommand.Play(round, plays.size, by, play)

/** Who leaves, or null for nobody. One answer takes the place of the other: a defender who stays bars nobody. */
internal fun Fight.announcing(leaver: Side?): List<FightCommand> =
    Side.entries.sortedBy { it == leaver }.map { FightCommand.Announce(round, it, leaves = it == leaver) }
