package orrery.app.ui.combat

import kotlinx.serialization.Serializable
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.frontier.hasBreakthrough
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.sheet.faction
import orrery.game.sheet.tracksTech
import orrery.game.sheet.upgradedUnits

private val MENTAK = FactionId("mentak")

/** The breakthrough that changes a unit, as the combat modifiers name it. */
private val CORSAIR = CombatModifierId("mentakbt")

/** The law that changes the units of the player it elected, as the combat modifiers name it too. */
private val PROPHECY = CombatModifierId("prophecy")

/** Whether the game records that law. */
private fun GameState.hasProphecy(): Boolean = laws().any { it.card?.value == PROPHECY.value }

/** Whether the law elected [seat]. */
private fun GameState.holdsProphecy(seat: SeatId): Boolean =
    laws().any { it.card?.value == PROPHECY.value && it.elected == Choice.Player(seat) }

/** The id the seat's units go by. */
private fun GameState.unitFaction(seat: SeatId): FactionId? = faction(seat)?.componentOwner

/**
 * This side as [seat] would field it. Counts, modifiers and the rest stay.
 *
 * Only what is known is set. A seat without a faction leaves the faction. A seat whose technology is tracked sets
 * exactly its upgrades. Otherwise its faction's starting upgrades are added to the ones chosen by hand, unless those
 * were chosen for another faction. The side keeps who that seat is, where no faction will say so. A Mentak seat that
 * has its breakthrough switches it on. Where the game records Prophecy of Ixth, it is on for who holds it and off for
 * the others.
 */
internal fun Party.playedBy(game: GameState, seat: SeatId): Party {
    val theirs = game.unitFaction(seat)
    val known = game.upgradedUnits(seat)
    val another = theirs != null && faction != null && faction != theirs
    val corsair = theirs == MENTAK && game.hasBreakthrough(seat)
    var on = if (corsair) modifiers + CORSAIR else modifiers
    if (game.hasProphecy()) on = on.with(PROPHECY, game.holdsProphecy(seat))
    return copy(
        modifiers = on,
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
 * The sides before anybody has chosen any: in a seat's turn that seat is the attacker, and the player of [mine], who
 * has this device to themselves, is on the other side where their seat has a faction; with no turn, they attack
 * (docs/UX.md, "Combat, who attacks").
 */
internal fun GameState.untouchedSides(mine: Set<SeatId> = emptySet()): Matchup {
    val active = activeSeat()
    fun party(seat: SeatId?) = seat?.takeIf { unitFaction(it) != null }?.let { Party().playedBy(this, it) } ?: Party()
    val own = mine.singleOrNull()?.takeIf { it != active }
    return if (active == null) {
        Matchup(attacker = party(own))
    } else {
        Matchup(attacker = Party().playedBy(this, active), defender = party(own))
    }
}

/**
 * The sides of a battle of [attacker] against [defender]: [kept], where it is of these two already, so that what was
 * entered for them stays; or else the two sides without units.
 */
internal fun GameState.sidesOf(kept: Matchup, attacker: SeatId, defender: SeatId): Matchup =
    kept.takeIf { playerOf(it.attacker)?.id == attacker && playerOf(it.defender)?.id == defender }
        ?: Matchup(attacker = Party().playedBy(this, attacker), defender = Party().playedBy(this, defender))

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

/**
 * What the game has put on the side of one seat, and so what follows the game there for as long as it is still so.
 * Null for what the table has set otherwise.
 */
@Serializable
internal data class Given(val upgraded: Set<UnitType>? = null, val prophecy: Boolean? = null)

private fun Set<CombatModifierId>.with(id: CombatModifierId, on: Boolean) = if (on) this + id else this - id

/**
 * The sides as the game now has them: the upgrades of a seat go with its technologies, and Prophecy of Ixth with its
 * law, while its side still has what was [given] to it. What the table has set otherwise is not touched.
 */
internal fun GameState.following(matchup: Matchup, given: Map<Int, Given>): Matchup =
    Side.entries.fold(matchup) { sides, side ->
        var party = sides.party(side)
        val seat = playerOf(party)?.id ?: return@fold sides
        val was = given[seat.index] ?: return@fold sides
        if (party.upgraded == was.upgraded) party = party.copy(upgraded = upgradedUnits(seat))
        if ((PROPHECY in party.modifiers) == was.prophecy) {
            party = party.copy(modifiers = party.modifiers.with(PROPHECY, holdsProphecy(seat)))
        }
        sides.with(side, party)
    }

/** Of the sides as entered, what is as the game has it, by seat. */
internal fun GameState.givenTo(matchup: Matchup): Map<Int, Given> = Side.entries.mapNotNull { side ->
    val party = matchup.party(side)
    val seat = playerOf(party)?.id ?: return@mapNotNull null
    val prophecy = PROPHECY in party.modifiers
    seat.index to Given(
        party.upgraded.takeIf { it == upgradedUnits(seat) },
        prophecy.takeIf { it == holdsProphecy(seat) },
    )
}.toMap()
