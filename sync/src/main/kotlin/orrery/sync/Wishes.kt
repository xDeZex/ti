package orrery.sync

import orrery.game.event.GameEvent
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.setup.keepsBounds

/** Milliseconds by which another device's acts may be ahead of this one's time, in case its clock was set meanwhile. */
private const val AHEAD = 60 * 60_000L

/** What [wish] becomes when it is done [at] that time; null for one that makes no sense in this game. */
fun GameLog.recordOf(wish: Wish, at: Long): Record? = when (wish) {
    is Do -> if (wish.events.areSound()) Act(at, wish.events) else null
    is TakeBack -> if (wish.acts in 1 until liveActs.size) undo(at, wish.acts) else null
    BringBack -> if (canRedo) redo(at) else null
    Unreadable -> null
}

/**
 * Whether what follows the first is what a device can have written that keeps to what [recordOf] asks of a wish. [now] is
 * this device's time.
 */
fun List<Record>.isPlausible(now: Long): Boolean = zipWithNext().all { (before, record) ->
    val sound = record !is Act || record.events.areSound()
    // A time ahead of this device's would hold up every act after it: none is older than the one before.
    sound && record.at in before.at..maxOf(before.at, now + AHEAD)
}

private fun List<GameEvent>.areSound() = isNotEmpty() && all(GameEvent::keepsBounds)

/** Whether [record] is what came of this. Somebody else's that is the same was meant the same. */
fun Wish.ledTo(record: Record): Boolean = when (this) {
    is Do -> record is Act && record.events == events
    is TakeBack -> record is Undo && record.acts == acts
    BringBack -> record is Redo
    Unreadable -> false
}
