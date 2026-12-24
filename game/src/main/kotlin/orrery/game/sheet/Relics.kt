package orrery.game.sheet

import orrery.catalog.Relic
import orrery.catalog.RelicId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.RelicGained
import orrery.game.event.RelicLost
import orrery.game.log.GameState
import orrery.game.setup.isPlaying

/** The relics the seat holds, in the order gained. */
fun GameState.relicsOf(seat: SeatId): List<RelicId> = sheet(seat).relics

/** Who holds the relic; null when nobody does. */
fun GameState.relicHolder(relic: RelicId): SeatId? = sheets.sheets.entries.find { relic in it.value.relics }?.key

/** The relics of this game that the seat does not hold, those of other seats among them. */
fun GameState.relicsFor(seat: SeatId): List<Relic> {
    val held = relicsOf(seat)
    return setup.ruleset.relics().filterNot { it.id in held }
}

/**
 * Takes the relic [from] whoever the screen showed it with; nothing when the seat has it already, or somebody else has
 * it by now.
 */
fun GameState.gainRelic(seat: SeatId, relic: RelicId, from: SeatId? = relicHolder(relic)): List<GameEvent> {
    if (from != relicHolder(relic) || !isPlaying(seat) || relic in relicsOf(seat)) return emptyList()
    return listOf(RelicGained(seat, relic)) + pointGained(seat, heldPoint(relic))
}

fun GameState.loseRelic(seat: SeatId, relic: RelicId): List<GameEvent> = if (relic in relicsOf(seat)) {
    listOf(RelicLost(seat, relic)) + pointLost(seat, heldPoint(relic))
} else {
    emptyList()
}

/** The source of the point that follows the relic; none for a relic that scores only now and then. */
internal fun GameState.heldPoint(relic: RelicId) = setup.ruleset.relic(relic)?.takeIf { it.vpMovable }?.vpSourceId

fun GameState.relicName(id: RelicId): String = setup.ruleset.relic(id)?.name ?: id.value
