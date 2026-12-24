package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.ObjectiveId
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.leaveOutAway
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
import orrery.game.clock.setTimer
import orrery.game.event.TimeAway
import orrery.game.event.VpGranted
import orrery.game.round.Phase
import orrery.game.score.VpSource
import orrery.game.score.nextGrant
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private const val MINUTE = 60_000L

private fun Script.summed(now: Long? = null) = gameSummary(CATALOG, log, now)

/** The next act comes [time] after the one before. */
private fun Script.after(time: Long) {
    now += time - 1_000
}

private fun Script.grant(seat: SeatId, points: Int) =
    act { listOf(VpGranted(nextGrant(), seat, VpSource.Manual(), points)) }

class GameSummaryTest {
    @Test
    fun `each round ends with what the table saw then, and the last one with what it sees now`() {
        val play = game(seats = 3) {
            points(ANNA, 2)
            everyonePasses()
            nextRound()
            points(BEN, 1)
        }
        assertEquals(
            listOf(
                RoundScores(1, mapOf(ANNA to 2, BEN to 0, CLEO to 0)),
                RoundScores(2, mapOf(ANNA to 2, BEN to 1, CLEO to 0)),
            ),
            play.summed().rounds,
        )
    }

    @Test
    fun `points by source add up to the score`() {
        val play = game(seats = 3) {
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
            addPoints(BEN, "custodians")
            points(BEN, 2)
        }
        val rows = play.summed().sources.getValue(BEN)
        assertEquals(
            listOf(
                SourcePoints(PointsFrom.PublicObjectives, 1),
                SourcePoints(PointsFrom.Custodians, 1),
                SourcePoints(PointsFrom.ByHand, 2),
            ),
            rows,
        )
        assertEquals(play.state.points(BEN), rows.sumOf { it.points })
    }

    @Test
    fun `what the target and zero cut off has a row of its own`() {
        val play = game(seats = 3) {
            grant(ANNA, 13)
            grant(BEN, -2)
        }
        val sources = play.summed().sources
        assertEquals(
            listOf(SourcePoints(PointsFrom.ByHand, 13), SourcePoints(PointsFrom.Limit, -3)),
            sources.getValue(ANNA),
        )
        assertEquals(
            listOf(SourcePoints(PointsFrom.ByHand, -2), SourcePoints(PointsFrom.Limit, 2)),
            sources.getValue(BEN),
        )
    }

    @Test
    fun `points stopped at the target or at zero are counted as given`() {
        val play = game(seats = 3) {
            points(ANNA, 9)
            reveal(ObjectiveId("conquer"))
            score(ANNA, ObjectiveId("conquer"))
            addPoints(BEN, "mutiny", -1)
            addPoints(BEN, "custodians")
        }
        val sources = play.summed().sources
        assertEquals(
            listOf(
                SourcePoints(PointsFrom.ByHand, 9),
                SourcePoints(PointsFrom.PublicObjectives, 2),
                SourcePoints(PointsFrom.Limit, -1),
            ),
            sources.getValue(ANNA),
        )
        assertEquals(1, sources.getValue(BEN).last { it.from == PointsFrom.Limit }.points)
        assertEquals(1, sources.getValue(BEN).sumOf { it.points })
    }

    @Test
    fun `the time up to an act belongs to the seat that was on the clock`() {
        val play = game(seats = 3) {
            after(2 * MINUTE)
            endTurn()
            after(MINUTE)
            endTurn()
        }
        val summary = play.summed()
        assertEquals(mapOf(ANNA to 2 * MINUTE, BEN to MINUTE, CLEO to 0L), summary.seatTime)
        assertEquals(3 * MINUTE, summary.phaseTime[Phase.Action])
        assertEquals(0L, summary.phaseTime[Phase.Status])
    }

    @Test
    fun `an undone act gives its time to the seat before it`() {
        val play = game(seats = 3) {
            after(MINUTE)
            endTurn()
            after(MINUTE)
            undo()
            after(MINUTE)
            endTurn()
        }
        assertEquals(mapOf(ANNA to 3 * MINUTE, BEN to 0L, CLEO to 0L), play.summed().seatTime)
    }

    @Test
    fun `the strategy phase waits for whoever picks`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            after(MINUTE)
            pick(1)
            after(2 * MINUTE)
            pick(2)
        }
        val summary = play.summed()
        assertEquals(mapOf(ANNA to MINUTE, BEN to 2 * MINUTE, CLEO to 0L), summary.seatTime)
        assertEquals(3 * MINUTE, summary.phaseTime[Phase.Strategy])
    }

    @Test
    fun `no time counts while the game is over`() {
        val play = game(seats = 3) {
            after(MINUTE)
            endGame(ANNA)
            after(60 * MINUTE)
            reopen()
        }
        val summary = play.summed()
        assertEquals(MINUTE, summary.seatTime[ANNA])
        assertEquals(MINUTE, summary.phaseTime.values.sum())
    }

    @Test
    fun `a pause does not count`() {
        val play = game(seats = 3) {
            after(MINUTE)
            act { pauseClock() }
            after(60 * MINUTE)
            act { resumeClock() }
            after(2 * MINUTE)
            endTurn()
        }
        val summary = play.summed()
        assertEquals(mapOf(ANNA to 3 * MINUTE, BEN to 0L, CLEO to 0L), summary.seatTime)
        assertEquals(3 * MINUTE, summary.phaseTime.values.sum())
    }

    @Test
    fun `time away counts only when the table says so`() {
        for ((count, expected) in listOf(false to MINUTE, true to 31 * MINUTE)) {
            val play = game(seats = 3) {
                after(30 * MINUTE)
                act { if (count) listOf(TimeAway(30 * MINUTE, true)) else leaveOutAway(30 * MINUTE, clock.lastAt) }
                after(MINUTE)
                endTurn()
            }
            val summary = play.summed()
            assertEquals(expected, summary.seatTime[ANNA])
            assertEquals(expected, summary.phaseTime[Phase.Action])
        }
    }

    @Test
    fun `a game that never had a timer has nothing to say of one`() {
        assertNull(game(seats = 3) { endTurn() }.summed().timer)
    }

    @Test
    fun `the timer counts each seat's turns, the longest of them, and what went beyond the allowance`() {
        val play = game(seats = 3) {
            act { setTimer(TimerRules.Default.copy(bank = MINUTE)) }
            // Anna takes seven minutes: one from the bank and one over.
            after(7 * MINUTE)
            endTurn()
            after(MINUTE)
            endTurn()
            after(MINUTE)
            endTurn()
            after(MINUTE)
            endTurn()
            act { setTimer(null) }
        }
        val timer = play.summed().timer!!
        assertEquals(TimerStats(2, 4 * MINUTE, 7 * MINUTE, fromBank = MINUTE, over = MINUTE), timer[ANNA])
        assertEquals(TimerStats(1, MINUTE, MINUTE, fromBank = 0, over = 0), timer[CLEO])
    }

    @Test
    fun `a turn with a strategy card in the middle is one turn`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            (1..6).forEach { pick(it) }
            startActionPhase()
            act { setTimer(TimerRules.Default) }
            after(MINUTE)
            play(1)
            after(MINUTE)
            everyonesDone()
            after(MINUTE)
            endTurn()
        }
        val timer = play.summed().timer!!
        assertEquals(TimerStats(1, 2 * MINUTE, 2 * MINUTE, fromBank = 0, over = 0), timer[ANNA])
        assertEquals(TimerStats(0, 0, 0, fromBank = 0, over = 0), timer[BEN])
    }

    @Test
    fun `the running interval counts only when now is given`() {
        val play = game(seats = 3)
        val last = play.log.liveActs.last().at
        assertEquals(0L, play.summed().seatTime[ANNA])
        assertEquals(MINUTE, play.summed(now = last + MINUTE).seatTime[ANNA])
    }

    private fun Script.toNextRound() {
        everyonePasses()
        nextRound()
        startActionPhase()
    }

    /** Every time in [summed] is part of one round and of one phase. */
    private fun GameSummary.addUp() = assertEquals(phaseTime.values.sum(), roundTime.values.sum())

    @Test
    fun `each round took the time up to the act that began the next one`() {
        val play = game(seats = 3) {
            after(10 * MINUTE)
            everyonePasses()
            after(5 * MINUTE)
            nextRound()
            startActionPhase()
            after(MINUTE)
            endTurn()
        }
        val summary = play.summed(now = play.now - 1_000 + 2 * MINUTE)
        val first = 15 * MINUTE + 2_000
        assertEquals(mapOf(1 to first, 2 to 3 * MINUTE + 1_000), summary.roundTime)
        summary.addUp()
    }

    @Test
    fun `an undone round change gives its time back to the round before`() {
        val play = game(seats = 3) {
            after(MINUTE)
            toNextRound()
            after(MINUTE)
            undo(2)
        }
        val summary = play.summed(now = play.now + MINUTE)
        assertEquals(setOf(1), summary.roundTime.keys)
        summary.addUp()

        val rewound = game(seats = 3) {
            after(MINUTE)
            toNextRound()
            after(MINUTE)
            endTurn()
            undo(2)
            redo()
            after(MINUTE)
            endTurn()
        }.summed()
        assertEquals(setOf(1, 2), rewound.roundTime.keys)
        rewound.addUp()
    }

    @Test
    fun `no round takes the time a game stood ended or paused`() {
        val play = game(seats = 3) {
            after(MINUTE)
            toNextRound()
            after(MINUTE)
            act { pauseClock() }
            after(60 * MINUTE)
            act { resumeClock() }
            endGame(ANNA)
            after(60 * MINUTE)
            reopen()
            after(MINUTE)
            endTurn()
        }
        val summary = play.summed()
        assertEquals(2 * MINUTE + 2_000, summary.roundTime[2])
        summary.addUp()
    }

    @Test
    fun `rounds add up with a turn timer and time left out`() {
        val play = game(seats = 3) {
            act { setTimer(TimerRules.Default) }
            after(MINUTE)
            toNextRound()
            after(30 * MINUTE)
            act { leaveOutAway(30 * MINUTE, clock.lastAt) }
            after(MINUTE)
            endTurn()
            undo()
            after(MINUTE)
            redo()
            after(MINUTE)
            endTurn()
        }
        val summary = play.summed(now = play.now + MINUTE)
        assertEquals(setOf(1, 2), summary.roundTime.keys)
        summary.addUp()
    }
}
