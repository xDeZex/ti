package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import orrery.app.ui.design.SeatChips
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
 * were chosen for another faction. A Mentak seat that has its breakthrough switches it on.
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
    )
}

/**
 * The sides before anybody has chosen any: in a seat's turn that seat is the attacker. One without a faction is not, as
 * no seat would show as chosen.
 */
internal fun GameState.untouchedSides(): Matchup = activeSeat()?.takeIf { unitFaction(it) != null }
    ?.let { Matchup(attacker = Party().playedBy(this, it)) } ?: Matchup()

/** Who plays [party], when that is sure: the only seat with its faction. */
internal fun GameState.playerOf(party: Party): Seat? =
    party.faction?.let { faction -> setup.seats.filter { unitFaction(it.id) == faction }.singleOrNull() }

/** Who fights on [side], one tap. A seat shows as chosen while the side has its faction. */
@Composable
internal fun SeatPicker(game: GameState, side: Side, party: Party, onChange: (Party) -> Unit) {
    val seats = game.setup.seats
    SeatChips(
        seats,
        { onChange(party.playedBy(game, it.id)) },
        chosen = seats.filter { party.faction != null && game.unitFaction(it.id) == party.faction }
            .map { it.id }
            .toSet(),
        description = { "${side.label} is ${it.name}" },
    )
}
