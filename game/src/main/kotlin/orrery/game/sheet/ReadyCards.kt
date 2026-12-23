package orrery.game.sheet

import orrery.game.event.GameEvent
import orrery.game.event.LeaderSet
import orrery.game.event.PhaseEntered
import orrery.game.event.PlanetExhaustedSet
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
internal fun GameState.readyPlanets(): List<GameEvent> = setup.seats.flatMap { seat ->
    planetsOf(seat.id)
        .filter { it.exhausted }
        .map { PlanetExhaustedSet(seat.id, it.planet.id, exhausted = false) }
}

/**
 * The events an act is told by: a status step, or the change of phase, speaks for the cards it readies, so that the
 * undo bar does not list them.
 */
internal fun List<GameEvent>.toTell(): List<GameEvent> =
    if (none { it is StatusStepDone || it is PhaseEntered }) this else filterNot { it.readiesACard() }

private fun GameEvent.readiesACard() =
    (this is PlanetExhaustedSet && !exhausted) || (this is LeaderSet && status == LeaderStatus.Ready)
