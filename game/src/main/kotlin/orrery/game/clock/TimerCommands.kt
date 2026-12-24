package orrery.game.clock

import orrery.game.SeatId
import orrery.game.event.BankChanged
import orrery.game.event.BanksToppedUp
import orrery.game.event.DecisionRestarted
import orrery.game.event.GameEvent
import orrery.game.event.TimerSet
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.score.isOver
import orrery.game.setup.isPlaying

// Every command gives nothing where it makes no sense, and all but the first nothing without a timer.

/**
 * The turn timer runs by [rules] from now on, or not at all when they are null. [from] is what the screen that was tapped
 * showed; nothing once that has changed, so that two devices that add the same half minute add one.
 */
fun GameState.setTimer(rules: TimerRules?, from: TimerRules? = clock.timer.rules): List<GameEvent> =
    if (setup.seats.isEmpty() || isOver() || from != clock.timer.rules || rules?.sound() == from) {
        emptyList()
    } else {
        listOf(TimerSet(rules?.sound()))
    }

/**
 * [seat]'s bank gets [millis] more, or less when they are negative; it stops at nothing. [given] is what the seat had
 * been given on the screen that was tapped. Nothing once that has changed, so that two devices that give the same
 * minute give one. A bank that runs shows another time every second, so that time cannot be what is compared.
 */
fun GameState.changeBank(seat: SeatId, millis: Long, given: Long = given(seat)): List<GameEvent> {
    val empty = clock.timer.banks[seat] == 0L && millis < 0
    return if (!timed() || given != given(seat) || !isPlaying(seat) || millis == 0L || empty) {
        emptyList()
    } else {
        listOf(BankChanged(seat, millis))
    }
}

/** Every bank gets [millis] more. Nothing once any seat has been given something else than [given], as above. */
fun GameState.topUpBanks(millis: Long, given: Map<SeatId, Long> = clock.timer.given): List<GameEvent> =
    if (!timed() || given != clock.timer.given || millis <= 0) emptyList() else listOf(BanksToppedUp(millis))

/**
 * [decision], the one the screen showed, begins afresh with the bank as it was. Nothing unless it is the one running, so
 * that a tap on a screen that lags restarts no other clock, and nothing when a clock has been restarted since the
 * [restarts] of that screen, so that two devices restart it once.
 */
fun GameState.restartDecision(decision: Decision, restarts: Int = clock.timer.restarts): List<GameEvent> =
    if (timed() && restarts == clock.timer.restarts && running() == decision) {
        listOf(DecisionRestarted(decision.seat))
    } else {
        emptyList()
    }

/**
 * Whether these change a time by a step. A second tap on the same screen is meant to change it once more, unlike a
 * second "End turn", so it is worth a word when nothing comes of it.
 */
fun List<GameEvent>.stepTimes(): Boolean = any { it is TimerSet || it is BankChanged || it is BanksToppedUp }

/** What the banks get when the game goes on to [phase]. */
internal fun GameState.bonusFor(phase: Phase): List<GameEvent> =
    if (phase == Phase.Strategy) topUpBanks(clock.timer.rules?.roundBonus ?: 0) else emptyList()

private fun GameState.timed() = clock.timer.rules != null && !isOver()
