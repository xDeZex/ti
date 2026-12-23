package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.NaaluTokenSet
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StatusStepDone
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.log.Command
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

/** What a second tap on the same button, or any tap once the game is over, must not do. */
class RepeatsTest {
    private val leadership = StrategyCardId("leadership")
    private val technology = StrategyCardId("technology")

    /** Anna has 1 and 4, Ben 3 and 5, Cleo 2 and 6. */
    private fun dealt() = game(seats = 3, startIn = Phase.Strategy) { pick(1, 3, 2, 4, 5, 6) }

    private fun Script.repeated(command: Command) {
        act(command)
        val records = log.records.size
        act(command)
        assertEquals(records, log.records.size)
    }

    @Test
    fun `a repeated tap changes no phase twice`() {
        val play = dealt()
        play.repeated { startActionPhase() }
        assertEquals(Phase.Action, play.state.round.phase)
        play.everyonePasses()
        play.repeated { finishStatus(Phase.Agenda) }
        assertEquals(Phase.Agenda, play.state.round.phase)
        play.repeated { nextRound() }
        assertEquals(2, play.state.round.number)
    }

    @Test
    fun `a repeated tap picks, plays, answers and hands on once`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        play.repeated { pick(leadership) }
        assertEquals(BEN, play.state.pickingSeat())
        play.startActionPhase()
        play.repeated { play(leadership) }
        play.repeated { answerSecondary(BEN, used = true) }
        play.repeated { closeSecondaries() }
        play.repeated { giveSpeaker(CLEO) }
        play.repeated { giveZeroToken(CLEO) }
        play.everyonePasses()
        play.repeated { finishStep(StatusStep.ReadyCards) }
    }

    @Test
    fun `the last pass, tapped twice, skips nothing of the status phase`() {
        val play = game(seats = 3) { repeat(2) { pass() } }
        play.repeated { pass(CLEO) }
        assertEquals(Phase.Status, play.state.round.phase)
    }

    @Test
    fun `a phase is only left from where its button stands`() {
        val turns = game(seats = 3).state
        assertEquals(emptyList(), turns.startActionPhase())
        assertEquals(emptyList(), turns.startStatusPhase())
        assertEquals(emptyList(), turns.finishStatus())
        assertEquals(emptyList(), dealt().state.startStatusPhase())
    }

    @Test
    fun `nobody outside the table gets a token`() {
        val state = game(seats = 3).state
        assertEquals(emptyList(), state.giveSpeaker(SeatId(7)))
        assertEquals(emptyList(), state.giveZeroToken(SeatId(7)))
    }

    /** One game in each phase, and one with a strategy card being played. */
    private fun everywhere() = listOf(
        game(seats = 3, startIn = Phase.Strategy) { pick(1) },
        dealt().apply { startActionPhase() },
        dealt().apply {
            startActionPhase()
            play(1)
        },
        game(seats = 3) { listOf(ANNA, BEN, CLEO).forEach { act { listOf(PassedSet(it, true)) } } },
        game(seats = 3) { everyonePasses() },
        game(seats = 3) {
            everyonePasses()
            act { finishStatus(Phase.Agenda) }
        },
    )

    private val commands = listOf<Command>(
        { pick(technology) },
        { startActionPhase() },
        { endTurn() },
        { pass() },
        { play(leadership) },
        { answerSecondary(BEN, used = true) },
        { closeSecondaries() },
        { giveSpeaker(BEN) },
        { giveZeroToken(BEN) },
        { startStatusPhase() },
        { finishStep(StatusStep.ReadyCards) },
        { finishStatus() },
        { nextRound() },
    )

    private val events = listOf(
        StrategyCardPicked(BEN, technology),
        StrategyCardPlayed(ANNA, leadership),
        SecondaryAnswered(BEN, true),
        SecondariesClosed,
        StatusStepDone(StatusStep.ReadyCards),
        SpeakerSet(BEN),
        NaaluTokenSet(BEN),
        ActiveSeatSet(BEN),
        PassedSet(ANNA, true),
    ) + Phase.entries.map(::PhaseEntered)

    @Test
    fun `once the game is over every command and event of the round does nothing, and reopening continues`() {
        everywhere().forEach { play ->
            val round = play.state.round
            val active = play.state.activeSeat()
            play.endGame(ANNA)
            assertNull(play.state.activeSeat())
            assertNull(play.state.pickingSeat())
            commands.forEach { assertEquals(emptyList(), play.state.it()) }
            events.forEach { event -> play.act { listOf(event) } }
            assertEquals(round, play.state.round)
            play.reopen()
            assertEquals(active, play.state.activeSeat())
        }
    }

    @Test
    fun `every command does something somewhere while the game runs`() {
        commands.forEachIndexed { index, command ->
            assertEquals(true, everywhere().any { it.state.command().isNotEmpty() }, "command $index")
        }
    }
}
