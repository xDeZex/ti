package orrery.game.round

import orrery.catalog.StrategyCardId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.NaaluTokenSet
import orrery.game.event.Passed
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.event.RoundEvent
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StatusStepDone
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.event.StrategyCardUnplayed
import orrery.game.event.StrategyCardsRenamed
import orrery.game.event.StrategyCardsReturned
import orrery.game.event.StrategyCardsSet
import orrery.game.event.TurnEnded
import orrery.game.event.TurnKept
import orrery.game.log.GameState
import orrery.game.setup.nameOf

internal fun summarize(state: GameState, event: RoundEvent): String = when (event) {
    is StrategyCardPicked -> "${state.nameOf(event.seat)} took ${state.nameOf(event.card)}"

    is StrategyCardsSet -> event.holders.entries.joinToString { (card, seat) ->
        seat?.let { "${state.nameOf(it)} has ${state.nameOf(card)}" } ?: "${state.nameOf(card)} put back"
    }

    // Part of the edit of the boxes, which says it already.
    is StrategyCardsRenamed -> ""

    // Part of an elimination, which says it already.
    is StrategyCardsReturned -> ""

    is StrategyCardPlayed -> "${state.nameOf(event.seat)} played ${state.nameOf(event.card)}"

    is StrategyCardUnplayed -> "${state.nameOf(event.card)} not used after all"

    is SecondaryAnswered -> {
        val card = state.round.strategicAction?.let { state.nameOf(it.card) } ?: "the secondary"
        "${state.nameOf(event.seat)} ${if (event.used) "used" else "skipped"} $card"
    }

    is SecondariesClosed -> {
        val card = state.round.strategicAction?.let { " with ${state.nameOf(it.card)}" }.orEmpty()
        "Everyone's done$card"
    }

    // The first is ended by a button, and Undo says what was pressed.
    is StatusStepDone -> if (event.step == StatusStep.ScoreObjectives) "Scoring done" else event.step.text

    is SpeakerSet -> "${state.nameOf(event.seat)} is speaker"

    is NaaluTokenSet -> event.seat?.let { "${state.nameOf(it)} has the 0 token" } ?: "0 token put back"

    is ActiveSeatSet -> "${state.nameOf(event.seat)}'s turn"

    // It says what did not change.
    is TurnKept -> ""

    is PassedSet -> "${state.nameOf(event.seat)} ${if (event.passed) "has passed" else "is back in"}"

    is TurnEnded -> "${state.nameOf(event.seat)} ended turn"

    is Passed -> "${state.nameOf(event.seat)} passed"

    is PhaseEntered -> when (event.phase) {
        Phase.Strategy -> "Round ${state.round.number + 1} began"
        Phase.Action -> "Action phase"
        Phase.Status -> "Status phase"
        Phase.Agenda -> "Agenda phase"
    }
}

private fun GameState.nameOf(card: StrategyCardId): String = setup.ruleset.strategyCard(card)?.name ?: card.value
