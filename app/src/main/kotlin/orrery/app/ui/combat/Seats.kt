package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.SeatGlyph
import orrery.catalog.FactionId
import orrery.combat.Party
import orrery.combat.Side
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.sheet.faction
import orrery.game.sheet.tracksTech
import orrery.game.sheet.upgradedUnits

/** The id the seat's units go by: the three Keleres variants share theirs. */
private fun GameState.unitFaction(seat: SeatId): FactionId? = faction(seat)?.let { it.ruleFactionId ?: it.id }

/**
 * This side as [seat] would field it. Counts, modifiers and the rest stay.
 *
 * Only what is known is set. A seat without a faction leaves the faction. A seat whose technology is tracked sets
 * exactly its upgrades. Otherwise its faction's starting upgrades are added to the ones chosen by hand, unless those
 * were chosen for another faction.
 */
internal fun Party.playedBy(game: GameState, seat: SeatId): Party {
    val theirs = game.unitFaction(seat)
    val known = game.upgradedUnits(seat)
    val another = theirs != null && faction != null && faction != theirs
    return copy(
        faction = theirs ?: faction,
        upgraded = if (game.tracksTech(seat) || another) known else upgraded + known,
    )
}

/** Who fights on [side], one tap. A seat shows as chosen while the side has its faction. */
@Composable
internal fun SeatPicker(game: GameState, side: Side, party: Party, targets: Dp, onChange: (Party) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        game.setup.seats.forEach { seat ->
            val theirs = game.unitFaction(seat.id)
            Choice(
                label = seat.name,
                description = "${side.label} is ${seat.name}",
                on = theirs != null && party.faction == theirs,
                modifier = Modifier.heightIn(min = targets),
                icon = { SeatGlyph(seat.color, Modifier.size(18.dp)) },
            ) { onChange(party.playedBy(game, seat.id)) }
        }
    }
}
