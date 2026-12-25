package orrery.game.log

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.event.GameEvent

/** One line of a game's file. [at] is in epoch milliseconds. */
@Serializable
sealed interface Record {
    val at: Long
}

/** One thing a person did. */
@Serializable
@SerialName("act")
data class Act(override val at: Long, val events: List<GameEvent>) : Record

/**
 * Withdraws the latest [acts] live acts, as many single undos would. One record, so that a rewind is saved whole or
 * not at all. A count below 1 withdraws nothing, and the first act stays however high it is.
 *
 * @property counted time that the oldest of them left out counts again, whatever was withdrawn before it. Otherwise it
 *   does so only where nothing was, which is all that games from before the field say
 */
@Serializable
@SerialName("undo")
data class Undo(override val at: Long, val acts: Int = 1, val counted: Boolean = false) : Record

/** Restores the latest [acts] withdrawn acts, as many single redos would. */
@Serializable
@SerialName("redo")
data class Redo(override val at: Long, val acts: Int = 1) : Record
