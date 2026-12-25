package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.game.event.RulesetEdited
import orrery.game.event.TurnEnded
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN

private const val HOUR = 60 * 60_000L

class WishesTest {
    private val turn = TurnEnded(ANNA)
    private val tooMany = RulesetEdited(BASE_GAME.copy(vpTarget = 101))

    /** Three live acts, so two that can be taken back. */
    private val log = GameLog(List(3) { Act(it.toLong(), listOf(turn)) })

    @Test
    fun `events become an act of the given time`() {
        val events = listOf(turn, RulesetEdited(BASE_GAME.copy(vpTarget = 100)))
        assertEquals(Act(9, events), log.recordOf(Do(events), at = 9))
    }

    @Test
    fun `no events, or one that is out of bounds, become nothing`() {
        for (events in listOf(emptyList(), listOf(tooMany), listOf(turn, tooMany), listOf(tooMany, turn))) {
            assertNull(log.recordOf(Do(events), at = 9), "$events")
        }
    }

    @Test
    fun `all acts but the first can be taken back, and at least one`() {
        for (acts in 1..2) assertEquals(Undo(9, acts), log.recordOf(TakeBack(acts), at = 9))
        for (acts in listOf(-1, 0, 3, Int.MAX_VALUE)) assertNull(log.recordOf(TakeBack(acts), at = 9), "$acts")
        // What is withdrawn already does not count.
        assertNull((log + Undo(3)).recordOf(TakeBack(2), at = 9))
    }

    @Test
    fun `an act is brought back only where one is withdrawn`() {
        assertEquals(Redo(9), (log + Undo(3)).recordOf(BringBack, at = 9))
        assertNull(log.recordOf(BringBack, at = 9))
    }

    @Test
    fun `a wish that cannot be read becomes nothing`() {
        assertNull((log + Undo(3)).recordOf(Unreadable, at = 9))
    }

    private fun follows(record: Record, before: Long = 1000, now: Long = 1000) =
        listOf(Redo(before), record).isPlausible(now)

    @Test
    fun `a record is as old as the one before or younger, up to an hour ahead of this device`() {
        val times = listOf(999L, 1000L, 1000 + HOUR, 1001 + HOUR)
        assertEquals(listOf(false, true, true, false), times.map { follows(Redo(it)) })
        assertEquals(listOf(false, true, true, false), times.map { follows(Undo(it)) })
        assertEquals(listOf(false, true, true, false), times.map { follows(Act(it, listOf(turn))) })
    }

    @Test
    fun `behind a record that is further ahead only its own time is left`() {
        val before = 2000 + HOUR
        val times = listOf(before - 1, before, before + 1)
        assertEquals(listOf(false, true, false), times.map { follows(Redo(it), before) })
    }

    @Test
    fun `an act has events, all of them within bounds`() {
        assertTrue(follows(Act(1000, listOf(turn, turn))))
        for (events in listOf(emptyList(), listOf(tooMany), listOf(turn, tooMany), listOf(tooMany, turn))) {
            assertFalse(follows(Act(1000, events)), "$events")
        }
    }

    @Test
    fun `every record is held to the one before it, and the first to nothing`() {
        val unsound = Act(5, emptyList())
        assertTrue(emptyList<Record>().isPlausible(now = 0))
        assertTrue(listOf(unsound).isPlausible(now = 0))
        assertTrue(listOf(unsound, Redo(5), Redo(7)).isPlausible(now = 0))
        assertFalse(listOf(unsound, Redo(7), Redo(6)).isPlausible(now = 0))
        assertFalse(listOf(unsound, Redo(4), Redo(7)).isPlausible(now = 0))
    }

    @Test
    fun `a wish led to the record that does the same, whenever that was`() {
        val done = Act(9, listOf(turn))
        val records = listOf(done, Act(9, listOf(TurnEnded(BEN))), Undo(9, 2), Undo(9, 1), Redo(9))
        fun led(wish: Wish) = records.map(wish::ledTo)
        assertEquals(listOf(true, false, false, false, false), led(Do(listOf(turn))))
        assertEquals(listOf(false, false, true, false, false), led(TakeBack(2)))
        assertEquals(listOf(false, false, false, false, true), led(BringBack))
        assertEquals(List(5) { false }, led(Unreadable))
    }
}
