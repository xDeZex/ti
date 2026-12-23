@file:Suppress("ktlint:standard:filename") // The family will grow; its file keeps the name.

package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
