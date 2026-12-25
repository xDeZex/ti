package orrery.game.round

import orrery.game.SeatId
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.RoundEvent
import orrery.game.event.SecondariesClosed
import orrery.game.event.StrategyCardPlayed
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnEnded
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.setup.nameOf

internal fun advise(state: GameState, event: RoundEvent): List<Advice> = when (event) {
    is Passed -> state.unplayedCards(event.seat).map { Advice("unplayed-card", "${it.name} is still unplayed.") } +
        listOfNotNull(passedAfterAction(state, event.seat), speakerDropped(state))

    is TurnEnded, is SecondariesClosed -> listOfNotNull(speakerDropped(state))

    is StrategyCardPlayed -> if (state.round.playedThisTurn) {
        listOf(Advice("second-action", "${state.nameOf(event.seat)} has already played a strategy card this turn."))
    } else {
        emptyList()
    }

    is PhaseEntered -> listOfNotNull(tooEarly(state, event.phase))

    is StrategyCardsSet -> tooMany(state, event)

    else -> emptyList()
}

/** A correction that gives a seat more cards than it may pick. */
private fun tooMany(state: GameState, event: StrategyCardsSet): List<Advice> {
    val before = state.round.picks
    val after = before + event.holders
    val allowed = state.setup.ruleset.picksPerSeat(state.setup.seats.size)
    return event.holders.values.filterNotNull().distinct().mapNotNull { seat ->
        val count = after.values.count { it == seat }
        Advice("too-many-cards", "${state.nameOf(seat)} would hold $count strategy cards.")
            .takeIf { count > allowed && count > before.values.count { it == seat } }
    }
}

/** Passing is a turn of its own. */
private fun passedAfterAction(state: GameState, seat: SeatId): Advice? = Advice(
    "passed-after-action",
    "${state.nameOf(seat)} has played a strategy card this turn; passing takes a turn of its own.",
).takeIf { state.round.playedThisTurn }

/** What ends the strategy card being played takes a speaker choice still owed with it. */
private fun speakerDropped(state: GameState): Advice? =
    Advice("speaker-unchosen", "The new speaker has not been chosen yet.").takeIf { state.speakerOwed() }

private fun tooEarly(state: GameState, next: Phase): Advice? = when (state.round.phase) {
    // A table that records no strategy cards at all has made up its mind.
    Phase.Strategy -> state.pickingSeat()?.takeIf { next == Phase.Action && state.round.picks.isNotEmpty() }
        ?.let { Advice("picks-missing", "${state.nameOf(it)} has not picked a strategy card yet.") }

    Phase.Status -> when {
        next == state.phaseAfterStatus() -> null
        next == Phase.Agenda -> Advice("custodians-there", "The custodians are still on Mecatol Rex.")
        next == Phase.Strategy -> Advice("agenda-skipped", "The custodians are gone, so an agenda phase comes first.")
        else -> null
    }

    else -> null
}
