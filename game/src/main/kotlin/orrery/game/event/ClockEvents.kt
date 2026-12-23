package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.SeatId
import orrery.game.clock.TimerRules

@Serializable
sealed interface ClockEvent : GameEvent

/** The clocks stand until the game is resumed or played on. */
@Serializable
@SerialName("clockPaused")
data object ClockPaused : ClockEvent

@Serializable
@SerialName("clockResumed")
data object ClockResumed : ClockEvent

/**
 * The table's answer to "count the time away?". When not [counted], up to [millis] of the time the clocks took in
 * with this very act come off again. When [counted] no clock changes; games of
 * earlier versions hold that, this one writes nothing then.
 */
@Serializable
@SerialName("timeAway")
data class TimeAway(val millis: Long, val counted: Boolean) : ClockEvent

/** The turn timer runs by [rules] from now on; null switches it off, and the banks stay as they are. */
@Serializable
@SerialName("timerSet")
data class TimerSet(val rules: TimerRules?) : ClockEvent

/** The seat's bank has [millis] more, or less when they are negative; it never goes below nothing. */
@Serializable
@SerialName("bankChanged")
data class BankChanged(val seat: SeatId, val millis: Long) : ClockEvent

/** The bank of every seat still in the game has [millis] more, as with a new round. */
@Serializable
@SerialName("banksToppedUp")
data class BanksToppedUp(val millis: Long) : ClockEvent

/**
 * All the time that [seat] has taken for what it decides at this moment is given back, what came from its bank too. A
 * null [seat] is the clock of the whole table.
 */
@Serializable
@SerialName("decisionRestarted")
data class DecisionRestarted(val seat: SeatId?) : ClockEvent
