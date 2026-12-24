package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import orrery.game.event.NoteSet
import orrery.testkit.ANNA

class LongRewindTest {
    /** Every later change of the game builds its log again, the rewind included. */
    @Test
    fun `a long rewind does not make every build of the log slow`() {
        val acts = List(50_000) { Act(it.toLong(), listOf(NoteSet(ANNA, "x"))) }
        val records = acts + Undo(50_000, acts.size - 1)
        val started = TimeSource.Monotonic.markNow()
        GameLog(records)
        val took = started.elapsedNow()
        assertTrue(took.inWholeMilliseconds < 1_000, "the log took $took to build")
    }
}
