package orrery.app.ui.combat

import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Losses
import orrery.combat.Play
import orrery.combat.Side

// What the players do to the battle as they see it. Every command of the screen is made here, since each has to name the
// moment it was meant for.

internal fun Fight.rolling(due: FightStep.Roll) = FightCommand.Roll(moment, due.side, due.roll)

internal fun Fight.taking(due: FightStep.TakeHits, losses: Losses) = FightCommand.Take(moment, due.side, losses)

internal fun Fight.choosing(due: FightStep.Choose, ships: Set<Int>) =
    FightCommand.Choose(moment, due.side, due.effect, ships)

/** Only one card says by what it does which it is. */
internal fun Fight.playing(by: Side, play: Play) =
    FightCommand.Play(moment, by, play, card = DIRECT_HIT.takeIf { play is Play.DirectHit })

/** The owner of space cannon that are due does not fire them. */
internal fun Fight.holding(due: FightStep.Roll) = FightCommand.Play(moment, due.side, Play.HoldFire(due.side))

internal const val DIRECT_HIT = "Direct Hit"

/** The play at this [place] was [card]; blank for one that nobody names. */
internal fun Fight.naming(place: Int, card: String) = FightCommand.Name(moment, place, card.trim().ifEmpty { null })

/** Who leaves, or null for nobody. One answer takes the place of the other: a defender who stays bars nobody. */
internal fun announcing(leaver: Side?): List<(Fight) -> FightCommand> = Side.entries.sortedBy { it == leaver }
    .map { side -> { now -> FightCommand.Announce(now.moment, side, leaves = side == leaver) } }
