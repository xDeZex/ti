package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.catalog.UnitProfile
import orrery.combat.Battlefield
import orrery.combat.Fight
import orrery.combat.MOST_AT_ONCE
import orrery.combat.Play
import orrery.combat.Ship
import orrery.combat.Side
import orrery.combat.canBlockRetreat
import orrery.combat.canForceRetreat
import orrery.combat.changeableRoll
import orrery.combat.enemy
import orrery.combat.extraDieFor
import orrery.combat.fits
import orrery.combat.standing

// What a card can do to ships and to the battle itself.

/** Stays in sight when it is [chosen], since what can be done with it then takes some of the height. */
@Composable
internal fun Modifier.keptInSight(chosen: Boolean): Modifier {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(chosen) {
        if (chosen) {
            // Once the acts have their place.
            withFrameNanos {}
            place.bringIntoView()
        }
    }
    return bringIntoViewRequester(place)
}

/** Ships of one side that something is to be done to. */
internal data class Picked(val on: Side, val ships: Set<Int> = emptySet())

/** The ships of both sides to choose from, those of [first] before the others. Those of one side go together. */
@Composable
internal fun ShipsByHand(fight: Fight, first: Side, picked: Picked, onPick: (Picked) -> Unit) =
    listOf(first, first.enemy).forEach { side ->
        // What fires beside the ships is none of them.
        val ships = fight.squads(side).flatMap { it.ships }.map { it.id }.toSet()
        val able =
            (fight.standing(side) + fight.extraDieFor(side, fight.changeableRoll)).map { it.id }.toSet() intersect ships
        if (able.isEmpty()) return@forEach
        val chosen = if (picked.on == side) picked.ships else emptySet()
        Squads(
            fight = fight,
            side = side,
            faction = null,
            player = null,
            tiles = { ship -> if (ship.id in able) tile(ship, side, chosen, onPick) else null },
            title = "${side.label}: ${fight.field.pieces(2)} to destroy or change",
        )
    }

private fun tile(ship: Ship, side: Side, chosen: Set<Int>, onPick: (Picked) -> Unit): ShipTile {
    val taken = ship.id in chosen
    return ShipTile(
        state = ship.state,
        word = ship.state.word,
        chosen = taken,
        said = ship.state.word,
        keep = true,
        act = if (taken) "leave it out" else "choose it",
        onTap = { onPick(Picked(side, if (taken) chosen - ship.id else chosen + ship.id)) },
    )
}

/** What can be done to the ships that are [picked]. All of it always stands there, so that no button moves. */
@Composable
internal fun ShipActs(fight: Fight, picked: Picked, onPlay: (Play) -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val (on, ships) = picked
    Text("${ships.size} ${fight.field.pieces(ships.size)} of ${on.the}", style = MaterialTheme.typography.bodyLarge)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            "Destroy" to Play.Destroy(on, ships),
            "Damage" to Play.Damage(on, ships),
            "Repair" to Play.Repair(on, ships),
            "Remove" to Play.Remove(on, ships),
            "One die more" to ships.singleOrNull()?.let { Play.ExtraDie(on, it, fight.changeableRoll) },
        ).forEach { (text, play) ->
            SecondaryButton(text, { play?.let(onPlay) }, enabled = play != null && fight.fits(play))
        }
    }
}

/** Ships of the [cards] that a card brings to the side of [by]. */
@Composable
internal fun Arrivals(field: Battlefield, by: Side, cards: List<UnitProfile>, onPlay: (Play) -> Unit) {
    if (cards.isEmpty()) return
    var count by remember { mutableIntStateOf(1) }
    Section("${field.pieces(2).capital()} that join ${by.the}") {
        Stepper("How many", count, { count = it }, 1..MOST_AT_ONCE)
        Padded {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cards.forEach { card ->
                    SecondaryButton(
                        card.name,
                        { onPlay(Play.Add(by, card, count)) },
                        Modifier.semantics { contentDescription = "Add $count ${card.name} to ${by.the}" },
                    )
                }
            }
        }
    }
}

/** Who has to leave or cannot, and a battle that is called off. */
@Composable
internal fun Endings(fight: Fight, by: Side, onPlay: (Play) -> Unit) {
    val sides = listOf(by, by.enemy)
    val rows = sides.filter(fight::canForceRetreat)
        .map { "${it.label} has to retreat after round ${fight.round}" to Play.Retreat(it, leaves = true) } +
        sides.filter(fight::canBlockRetreat)
            .map { "${it.the.capital()} cannot retreat" to Play.Retreat(it, leaves = false) } +
        listOf("The battle ends as a draw" to Play.Draw(by)).filter { (_, play) -> fight.fits(play) }
    if (rows.isEmpty()) return
    Section("Retreat and end") {
        rows.forEach { (text, play) -> ListRow(text, { onPlay(play) }) }
    }
}
