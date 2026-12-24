package orrery.app.ui.combat

import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.frontier.hasBreakthrough
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.sheet.faction
import orrery.game.sheet.tracksTech
import orrery.game.sheet.upgradedUnits

private val MENTAK = FactionId("mentak")

/** The breakthrough that changes a unit, as the combat modifiers name it. */
private val CORSAIR = CombatModifierId("mentakbt")

/** The id the seat's units go by. */
private fun GameState.unitFaction(seat: SeatId): FactionId? = faction(seat)?.componentOwner

/**
 * This side as [seat] would field it. Counts, modifiers and the rest stay.
 *
 * Only what is known is set. A seat without a faction leaves the faction. A seat whose technology is tracked sets
 * exactly its upgrades. Otherwise its faction's starting upgrades are added to the ones chosen by hand, unless those
 * were chosen for another faction. The side keeps who that seat is, where no faction will say so. A Mentak seat that has its breakthrough switches it on.
 */
internal fun Party.playedBy(game: GameState, seat: SeatId): Party {
    val theirs = game.unitFaction(seat)
    val known = game.upgradedUnits(seat)
    val another = theirs != null && faction != null && faction != theirs
    val corsair = theirs == MENTAK && game.hasBreakthrough(seat)
    return copy(
        modifiers = if (corsair) modifiers + CORSAIR else modifiers,
        faction = theirs ?: faction,
        upgraded = if (game.tracksTech(seat) || another) known else upgraded + known,
        player = seat.index.takeIf { theirs == null },
    )
}

/** This side with another [faction]. One that a seat of the [game] plays says who fights. */
internal fun Party.fielding(game: GameState?, faction: FactionId?): Party {
    val taken = game != null && faction != null && game.setup.seats.any { game.unitFaction(it.id) == faction }
    return copy(faction = faction, player = player.takeUnless { taken })
}

/**
 * The sides before anybody has chosen any: in a seat's turn that seat is the attacker, where it has a faction, and the
 * player of [mine], who has this device to themselves, is on the other side; with no turn, they attack
 * (docs/UX.md, "Combat, who attacks").
 */
internal fun GameState.untouchedSides(mine: Set<SeatId> = emptySet()): Matchup {
    val active = activeSeat()
    fun party(seat: SeatId?) = seat?.takeIf { unitFaction(it) != null }?.let { Party().playedBy(this, it) } ?: Party()
    val own = mine.singleOrNull()?.takeIf { it != active }
    return if (active == null) {
        Matchup(attacker = party(own))
    } else {
        Matchup(attacker = party(active), defender = party(own))
    }
}

/** The side of the one player who has this device to themselves, where it is in this fight. */
internal fun GameState.sideOf(matchup: Matchup, mine: Set<SeatId>): Side? =
    mine.singleOrNull()?.let { own -> Side.entries.singleOrNull { playerOf(matchup.party(it))?.id == own } }

/** Who can be meant by [party]: the seat that was tapped, while it has no faction, or else those with its faction. */
private fun GameState.playersOf(party: Party): List<Seat> {
    val tapped = setup.seats.filter { it.id.index == party.player && unitFaction(it.id) == null }
    return tapped.ifEmpty { setup.seats.filter { party.faction != null && unitFaction(it.id) == party.faction } }
}

/** Who plays [party], when that is sure. */
internal fun GameState.playerOf(party: Party): Seat? = playersOf(party).singleOrNull()
