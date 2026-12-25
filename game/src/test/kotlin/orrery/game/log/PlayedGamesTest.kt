package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.game.clock.phaseTime
import orrery.game.clock.seatTime
import orrery.game.round.Phase
import orrery.game.round.TurnId
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.finishStatus
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.round.pickingSeat
import orrery.game.round.startActionPhase
import orrery.game.round.startStatusPhase
import orrery.game.score.isOver
import orrery.game.score.points
import orrery.game.setup.seatsPlaying
import orrery.testkit.CATALOG
import orrery.testkit.SOAK
import orrery.testkit.randomGame

/** What holds in long games made of the taps players can make, checked all along the way. */
class PlayedGamesTest {
    /** As a game is saved. */
    private val json = Json { classDiscriminator = "t" }

    private val seeds = 1..if (SOAK) 40 else 20
    private val steps = if (SOAK) 2_500 else 300

    /** Every so many records the game is looked at. */
    private val stride = if (SOAK) 37 else 13

    @Test
    fun `a long game stays sound`() = seeds.forEach { seed ->
        val play = randomGame(seed, steps, senseless = false)
        var log = GameLog()
        var state = fold(CATALOG, log)
        play.log.records.forEachIndexed { index, record ->
            log += record
            state = if (record is Act) state + record else fold(CATALOG, log)
            if (index % stride == 0 || index == play.log.records.lastIndex) {
                val where = "seed $seed, record $index"
                assertEquals(fold(CATALOG, log), state, where)
                state.assertGoesOn(where)
                state.assertOneHolder(where)
                state.assertTimes(record.at, where)
                state.assertSummed(log, where)
            }
        }
        val lines = log.records.map { json.encodeToString(Record.serializer(), it) }
        assertEquals(log, GameLog(lines.map { json.decodeFromString(Record.serializer(), it) }), "seed $seed")
    }

    /** Whatever has happened, some tap leads on. */
    private fun GameState.assertGoesOn(where: String) {
        if (isOver() || seatsPlaying().isEmpty()) return
        val goesOn = when (round.phase) {
            Phase.Strategy -> pickingSeat() != null || startActionPhase().isNotEmpty()

            Phase.Action ->
                if (activeSeat() != null) {
                    pass().isNotEmpty() && endTurn().isNotEmpty()
                } else {
                    startStatusPhase().isNotEmpty()
                }

            Phase.Status -> finishStatus().isNotEmpty()

            Phase.Agenda -> nextRound().isNotEmpty()
        }
        assertTrue(goesOn, "no way on from ${round.phase}, $where")
        // A button drawn before the turn went by.
        val old = TurnId(round.number, round.turnsEnded - 1)
        activeSeat()?.let { assertEquals(emptyList(), endTurn(it, old) + pass(it, old), "a stale turn, $where") }
    }

    private fun GameState.assertOneHolder(where: String) {
        listOf(
            "planet" to sheets.sheets.values.flatMap { it.planets.keys },
            "relic" to sheets.sheets.values.flatMap { it.relics },
            "grant" to score.grants.map { it.id },
            "law" to agenda.laws.map { it.id },
        ).forEach { (what, ids) -> assertEquals(ids.distinct(), ids, "a $what twice, $where") }
    }

    private fun GameState.assertTimes(now: Long, where: String) {
        val phases = Phase.entries.map { phaseTime(it, now) }
        val seats = setup.seats.map { seatTime(it.id, now) }
        assertTrue((phases + seats).all { it >= 0 }, "a negative time, $where")
    }

    private fun GameState.assertSummed(log: GameLog, where: String) {
        val summary = gameSummary(CATALOG, log)
        setup.seats.forEach { seat ->
            val sources = summary.sources[seat.id].orEmpty().sumOf { it.points }
            assertEquals(points(seat.id), sources, "the sources of ${seat.id}, $where")
            assertEquals(points(seat.id), summary.rounds.last().points[seat.id], "the last round of ${seat.id}, $where")
        }
    }
}
