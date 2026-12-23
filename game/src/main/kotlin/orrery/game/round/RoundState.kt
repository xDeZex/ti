package orrery.game.round

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.Ruleset
import orrery.game.SeatId
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.RoundEvent
import orrery.game.event.TurnEnded
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.game.setup.nameOf
import orrery.game.setup.seat

@Serializable
enum class Phase {
    @SerialName("strategy")
    Strategy,

    @SerialName("action")
    Action,

    @SerialName("status")
    Status,

    @SerialName("agenda")
    Agenda,
}

/** [lastTurn] is the seat whose turn ended last in this round; whose turn it is now is the query `activeSeat()`. */
data class RoundState(
    val number: Int = 1,
    val phase: Phase = Phase.Strategy,
    val lastTurn: SeatId? = null,
    val passed: Set<SeatId> = emptySet(),
)

internal fun reduce(state: GameState, event: RoundEvent, at: Long): RoundState {
    val round = state.round
    return when (event) {
        is TurnEnded -> if (state.mayAct(event.seat)) round.copy(lastTurn = event.seat) else round

        is Passed -> if (state.mayAct(event.seat)) {
            round.copy(lastTurn = event.seat, passed = round.passed + event.seat)
        } else {
            round
        }

        is PhaseEntered -> when {
            state.isOver() -> round
            event.phase == Phase.Strategy -> RoundState(number = round.number + 1)
            else -> round.copy(phase = event.phase)
        }
    }
}

private fun GameState.mayAct(seat: SeatId) =
    !isOver() && round.phase == Phase.Action && seat(seat) != null && seat !in round.passed

internal fun advise(state: GameState, ruleset: Ruleset, event: RoundEvent): List<Advice> = emptyList()

internal fun summarize(state: GameState, event: RoundEvent): String = when (event) {
    is TurnEnded -> "${state.nameOf(event.seat)} ended turn"

    is Passed -> "${state.nameOf(event.seat)} passed"

    is PhaseEntered -> when (event.phase) {
        Phase.Strategy -> "Round ${state.round.number + 1} began"

        Phase.Action -> ""

        // Always follows something worth saying.
        Phase.Status -> "Status phase"

        Phase.Agenda -> "Agenda phase"
    }
}
