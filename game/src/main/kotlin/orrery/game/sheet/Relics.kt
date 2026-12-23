package orrery.game.sheet

import orrery.catalog.Relic
import orrery.catalog.RelicId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.RelicGained
import orrery.game.event.RelicLost
import orrery.game.log.GameState

/** The relics the seat holds, in the order gained. */
fun GameState.relicsOf(seat: SeatId): List<RelicId> = sheet(seat).relics

/** Who holds the relic; null when nobody does. */
fun GameState.relicHolder(relic: RelicId): SeatId? = sheets.sheets.entries.find { relic in it.value.relics }?.key

/** The relics of this game that the seat does not hold, those of other seats among them. */
fun GameState.relicsFor(seat: SeatId): List<Relic> {
    val held = relicsOf(seat)
    return setup.ruleset.relics().filterNot { it.id in held }
}

/** Takes the relic from whoever had it; nothing when the seat has it already. */
fun GameState.gainRelic(seat: SeatId, relic: RelicId): List<GameEvent> =
    if (relic in relicsOf(seat)) emptyList() else listOf(RelicGained(seat, relic))

fun GameState.loseRelic(seat: SeatId, relic: RelicId): List<GameEvent> =
    if (relic in relicsOf(seat)) listOf(RelicLost(seat, relic)) else emptyList()

fun GameState.relicName(id: RelicId): String = setup.ruleset.relic(id)?.name ?: id.value
