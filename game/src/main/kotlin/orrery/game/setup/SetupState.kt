package orrery.game.setup

import orrery.catalog.Catalog
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.event.SetupEvent
import orrery.game.log.Advice
import orrery.game.log.GameState

/**
 * [seats] stand in table order, so a seat's id is its index. [firstSpeaker] held the token when the game began; who
 * holds it now is the query `speaker()`.
 */
data class SetupState(val seats: List<Seat>, val firstSpeaker: SeatId, val ruleset: Ruleset) {
    companion object {
        internal fun initial(catalog: Catalog) = SetupState(
            seats = emptyList(),
            firstSpeaker = SeatId(0),
            ruleset = Ruleset(RulesetConfig(false, false, vpTarget = 10, galacticEvents = emptySet()), catalog),
        )
    }
}

internal fun reduce(state: GameState, event: SetupEvent, at: Long): SetupState = when (event) {
    is GameCreated -> if (state.setup.seats.isEmpty()) created(state.setup, event) else state.setup
}

private fun created(setup: SetupState, event: GameCreated) = SetupState(
    seats = event.seats.mapIndexed { index, seat -> seat.copy(id = SeatId(index)) },
    firstSpeaker = event.speaker.takeIf { it.index in event.seats.indices } ?: SeatId(0),
    // A damaged file may hold a target no score can be kept to.
    ruleset = setup.ruleset.with(event.ruleset.copy(vpTarget = event.ruleset.vpTarget.coerceAtLeast(1))),
)

internal fun advise(state: GameState, ruleset: Ruleset, event: SetupEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: SetupEvent): String = when (event) {
    is GameCreated -> "Game started"
}
