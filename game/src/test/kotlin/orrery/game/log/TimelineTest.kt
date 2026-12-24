package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script
import orrery.testkit.game

class TimelineTest {
    /** Two rounds, a winner at the end. */
    private fun finished() = game(seats = 3) {
        points(BEN, 4)
        endTurn()
        everyonePasses()
        StatusStep.entries.forEach { step -> act { finishStep(step) } }
        finishStatus()
        points(ANNA, 2)
        points(BEN, 6)
        endGame(BEN)
    }

    private fun Script.timeline() = timeline(CATALOG, log.liveActs)

    @Test
    fun `lists every live act newest first, worded in the state it was done in`() {
        val play = finished()
        val acts = play.log.liveActs
        val entries = play.timeline()

        assertEquals(acts, entries.map { it.act }.reversed())
        assertEquals(
            acts.indices.map { summary(fold(CATALOG, acts.take(it)), acts[it]) },
            entries.map { it.text }.reversed(),
        )
        assertEquals(acts.indices.toList(), entries.map { it.undoes })
        assertEquals("Ben won", entries.first().text)
    }

    @Test
    fun `an act belongs to the round it was done in, and the one that begins a round to that round`() {
        val entries = finished().timeline()

        val began = entries.indexOfFirst { "Round 2 began" in it.text }
        assertEquals(listOf(2, 1), listOf(entries[began].round, entries[began + 1].round))
        assertEquals(List(began + 1) { 2 }, entries.take(began + 1).map { it.round })
        assertEquals(1, entries.last().round)
    }

    @Test
    fun `withdrawn acts are not listed`() {
        val play = finished()
        val before = play.timeline()

        play.undo(2)

        assertEquals(before.drop(2).map { it.act }, play.timeline().map { it.act })
    }

    @Test
    fun `a rewind to any act leaves it the latest, and redo restores the same state`() {
        finished().timeline().forEach { entry ->
            val play = finished()
            val state = play.state
            val entries = play.timeline()

            play.undo(entry.undoes)
            assertEquals(entry.act, play.timeline().first().act)
            assertEquals(entries.drop(entry.undoes).map { it.text }, play.timeline().map { it.text })

            repeat(entry.undoes) { play.redo() }
            assertEquals(state, play.state)
            assertEquals(entries, play.timeline())
        }
    }
}
