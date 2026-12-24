package orrery.game.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.fold
import orrery.game.log.plus
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.round.pick
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private const val START = 1_000_000L

/** A game of three on the clock since [START]. */
private fun shared(startIn: Phase = Phase.Action): Script = game(seats = 3, startIn = startIn).apply {
    now = START
    act { setTimer(TimerRules.Default) }
}

private fun Script.at(millis: Long) = apply { now = START + millis }

/** The banks and the running clock a minute after the last record. */
private fun Script.seen(): Pair<List<Long?>, Countdown?> {
    val at = state.clock.lastAt!! + MINUTE
    return listOf(ANNA, BEN, CLEO).map { state.bank(it, at) } to state.countdown(at)
}

/** Devices share one game: the timer follows from the records alone, in whatever order their commands land. */
class SharedTimerTest {
    @Test
    fun `a device that adds act by act sees the clock of one that reads the whole log`() {
        val play = shared()
        var kept: GameState = play.state
        fun step(millis: Long, change: Script.() -> Unit) {
            play.at(millis).change()
            val record = play.log.records.last()
            kept = if (record is Undo || record is Redo) fold(CATALOG, play.log) else kept + play.log.liveActs.last()
            val whole = fold(CATALOG, GameLog(play.log.records))
            listOf(millis, millis + 20 * MINUTE).forEach {
                assertEquals(whole.countdown(START + it), kept.countdown(START + it))
            }
            assertEquals(whole, kept)
        }
        step(7 * MINUTE) { endTurn() }
        step(8 * MINUTE) { undo() }
        step(9 * MINUTE) { act { changeBank(BEN, MINUTE) } }
        step(10 * MINUTE) { redo() }
        step(12 * MINUTE) { endTurn() }
        step(13 * MINUTE) { undo(2) }
        step(14 * MINUTE) { redo() }
        step(15 * MINUTE) { endTurn() }
    }

    private fun inEitherOrder(one: Command, other: Command, startIn: Phase = Phase.Action) {
        val seen = listOf(listOf(one, other), listOf(other, one)).map { commands ->
            val play = shared(startIn)
            commands.forEach { play.at(12 * MINUTE).act(it) }
            play.seen()
        }
        assertEquals(seen[0], seen[1])
    }

    @Test
    fun `a bank changed from another device lands on its seat, before or after the move passes on`() {
        for (seat in listOf(ANNA, BEN)) {
            inEitherOrder({ changeBank(seat, MINUTE) }, { endTurn(ANNA) })
            inEitherOrder({ changeBank(seat, MINUTE) }, pickOf(ANNA), Phase.Strategy)
        }
        inEitherOrder({ topUpBanks(MINUTE) }, { topUpBanks(2 * MINUTE) })
    }

    @Test
    fun `the same minute given on two devices is given once, also while the bank runs`() {
        val play = shared()
        val shown = play.state
        play.at(6 * MINUTE).act { changeBank(ANNA, MINUTE, shown.given(ANNA)) }
        val once = play.state
        assertEquals(emptyList(), once.changeBank(ANNA, MINUTE, shown.given(ANNA)))
        assertEquals(emptyList(), once.topUpBanks(MINUTE, shown.clock.timer.given))
        // Another seat's bank is as that screen showed it.
        assertEquals(1, once.changeBank(BEN, MINUTE, shown.given(BEN)).size)
    }

    @Test
    fun `everyone's minute given on two devices is given once`() {
        val play = shared()
        val shown = play.state
        play.at(MINUTE).act { topUpBanks(MINUTE, shown.clock.timer.given) }
        assertEquals(emptyList(), play.state.topUpBanks(MINUTE, shown.clock.timer.given))
        assertEquals(emptyList(), play.state.changeBank(BEN, MINUTE, shown.given(BEN)))
    }

    @Test
    fun `a bank that only ran, or whose change was undone, is still as the screen showed it`() {
        val play = shared()
        val shown = play.state
        play.at(7 * MINUTE).act { endTurn() }
        assertEquals(1, play.state.changeBank(ANNA, MINUTE, shown.given(ANNA)).size)
        play.at(7 * MINUTE).act { changeBank(ANNA, MINUTE) }
        play.at(8 * MINUTE).undo()
        assertEquals(1, play.state.changeBank(ANNA, MINUTE, shown.given(ANNA)).size)
    }

    @Test
    fun `less than there was to take counts as what was taken`() {
        val play = shared()
        val bank = play.state.bank(ANNA, START)!!
        play.at(0).act { changeBank(ANNA, -bank - MINUTE) }
        assertEquals(-bank, play.state.given(ANNA))
        play.at(0).act { changeBank(ANNA, bank) }
        assertEquals(play.state.given(BEN), play.state.given(ANNA))
    }

    /** The first card, picked on a screen that showed [seat] to pick. */
    private fun pickOf(seat: SeatId): Command = {
        val first = setup.ruleset.strategyCards().first().id
        if (onTheMove() == seat) pick(first) else emptyList()
    }

    @Test
    fun `a turn ended on two devices ends once`() {
        val play = shared()
        play.at(MINUTE).act { endTurn(ANNA) }
        play.at(2 * MINUTE).act { endTurn(ANNA) }
        assertEquals(BEN, play.state.countdown(START + 2 * MINUTE)!!.decision.seat)
        assertEquals(1, play.state.round.turnsEnded)
    }

    @Test
    fun `the same step of the rules made on two devices is made once`() {
        val play = shared()
        val shown = play.state.clock.timer.rules!!
        val longer = shown.copy(turn = 6 * MINUTE)
        play.at(MINUTE).act { setTimer(longer, from = shown) }
        assertEquals(emptyList(), play.state.setTimer(longer.copy(turn = 7 * MINUTE), from = shown))
        assertEquals(
            emptyList(),
            play.state.setTimer(shown.copy(bank = 0), from = shown),
            "another time of them neither",
        )
        assertEquals(emptyList(), play.state.setTimer(null, from = shown))
        assertEquals(1, play.state.setTimer(null, from = longer).size)
    }

    @Test
    fun `a timer switched on on two devices is switched on once`() {
        val play = game(seats = 3)
        play.act { setTimer(TimerRules.Default, from = null) }
        assertEquals(emptyList(), play.state.setTimer(TimerRules.Default.copy(turn = MINUTE), from = null))
    }

    @Test
    fun `a clock restarted on two devices is restarted once, and an undo lets it be restarted again`() {
        val play = shared()
        val shown = play.state
        val running = shown.countdown(START)!!.decision
        val restarts = shown.clock.timer.restarts
        play.at(2 * MINUTE).act { restartDecision(running, restarts) }
        assertEquals(emptyList(), play.state.restartDecision(running, restarts))
        assertEquals(1, play.state.restartDecision(running).size)
        play.at(3 * MINUTE).undo()
        assertEquals(1, play.state.restartDecision(running, restarts).size)
    }

    @Test
    fun `a restart from a screen that lags restarts nothing`() {
        val play = shared()
        val shown = play.state.countdown(START)!!.decision
        play.at(MINUTE).act { endTurn() }
        assertEquals(emptyList(), play.state.restartDecision(shown))
    }

    @Test
    fun `a device whose clock lags shows the time as of the last record`() {
        val play = shared()
        play.at(7 * MINUTE).act { changeBank(BEN, MINUTE) }
        val last = play.state.countdown(START + 7 * MINUTE)
        assertEquals(last, play.state.countdown(START))
        assertEquals(last, play.state.countdown(0))
        assertEquals(8 * MINUTE, last!!.left)
    }

    @Test
    fun `records of the same millisecond take no time, and undo and redo among them neither`() {
        val play = shared()
        play.at(MINUTE).endTurn()
        play.at(MINUTE).endTurn()
        play.at(MINUTE).act { topUpBanks(MINUTE) }
        play.at(MINUTE).act { topUpBanks(MINUTE) }
        play.at(MINUTE).undo(3)
        play.at(MINUTE).redo()
        play.at(MINUTE).redo()
        play.at(MINUTE).redo()
        assertEquals(CLEO, play.state.countdown(START + MINUTE)!!.decision.seat)
        assertEquals(5 * MINUTE, play.state.countdown(START + MINUTE)!!.allowance)
        assertEquals(listOf(12 * MINUTE, 12 * MINUTE, 12 * MINUTE), play.seen().first)
    }
}
