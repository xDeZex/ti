package orrery.game.clock

import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.GameEvent
import orrery.game.log.Act
import orrery.game.log.GameState
import orrery.game.score.isOver

// While a battle is fought the app pauses the clocks itself. The two acts it writes for that are a pause and a resume
// said twice: every version reads them as what they are, and this one can tell them from a tap on Pause or Resume.

private val HOLD = listOf(ClockPaused, ClockPaused)

private val RELEASE = listOf(ClockResumed, ClockResumed)

/** The clocks stand because of a battle: nobody tapped Pause. */
val GameState.pausedForBattle: Boolean get() = clock.paused && clock.forBattle && !isOver()

/** A battle has begun. Nothing where no turn clock runs, a pause already made included. */
fun GameState.holdForBattle(): List<GameEvent> =
    if (clock.timer.rules == null || clock.paused || isOver() || running() == null) emptyList() else HOLD

/** The battle is over or put away. Ends only the pause that [holdForBattle] made. */
fun GameState.releaseFromBattle(): List<GameEvent> = if (pausedForBattle) RELEASE else emptyList()

/** Whether the clock is paused for a battle once [act] is done, having met it [paused] and [forBattle]. */
internal fun Act.pausesForBattle(paused: Boolean, forBattle: Boolean): Boolean =
    if (ClockPaused in events && !paused) events == HOLD else forBattle

/** What is said of one of these two acts; null for any other. */
internal fun saidOfBattle(events: List<GameEvent>): String? = when (events) {
    HOLD -> "Paused for the battle"
    RELEASE -> "Resumed after the battle"
    else -> null
}
