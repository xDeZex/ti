package orrery.game.sheet

import orrery.catalog.PlanetId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.LeaderSet
import orrery.game.event.PhaseEntered
import orrery.game.event.PlanetExhaustedSet
import orrery.game.event.SeatEdited
import orrery.game.event.StatusStepDone
import orrery.game.log.GameState

/**
 * Readies every exhausted planet and leader the sheets hold, at every seat; nothing where none is exhausted. A locked
 * or purged leader stays as it is.
 */
internal fun GameState.readyCards(): List<GameEvent> = readyPlanets() +
    setup.seats.flatMap { seat ->
        leadersOf(seat.id)
            .filter { it.status == LeaderStatus.Exhausted }
            .map { LeaderSet(seat.id, it.leader.id, LeaderStatus.Ready) }
    }

/** The planets alone, as the end of the agenda phase readies them: the votes exhausted them. */
internal fun GameState.readyPlanets(): List<GameEvent> = setup.seats.flatMap { readyPlanets(it.id) }

/** The home planets [seat] holds of its own faction. */
internal fun GameState.readyHomePlanets(seat: SeatId): List<GameEvent> {
    val home = faction(seat)?.homePlanets.orEmpty()
    return readyPlanets(seat) { it in home }
}

private fun GameState.readyPlanets(seat: SeatId, which: (PlanetId) -> Boolean = { true }): List<GameEvent> =
    planetsOf(seat)
        .filter { it.exhausted && which(it.planet.id) }
        .map { PlanetExhaustedSet(seat, it.planet.id, exhausted = false) }

/**
 * The events an act is told by: a status step, the change of phase or a faction turned over speaks for the cards it
 * readies, so that the undo bar does not list them.
 */
internal fun List<GameEvent>.toTell(): List<GameEvent> = if (none {
        it is StatusStepDone || it is PhaseEntered || it is SeatEdited
    }
) {
    this
} else {
    filterNot { it.readiesACard() }
}

private fun GameEvent.readiesACard() =
    (this is PlanetExhaustedSet && !exhausted) || (this is LeaderSet && status == LeaderStatus.Ready)
