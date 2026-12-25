package orrery.game.clock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.abstain
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.agenda.resolveAgenda
import orrery.game.event.PhaseEntered
import orrery.game.log.Command
import orrery.game.log.GameLog
import orrery.game.log.fold
import orrery.game.log.setEliminated
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.closeSecondaries
import orrery.game.round.endTurn
import orrery.game.round.finishStatus
import orrery.game.round.finishStep
import orrery.game.round.giveSpeaker
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.round.pick
import orrery.game.round.play
import orrery.game.round.startActionPhase
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private const val START = 1_000_000L
private const val SECOND = 1_000L

/** Five minutes a turn, ten in the bank. */
private val RULES = TimerRules.Default

/** A game of three with the timer on since [START], when Anna's turn begins. */
private fun timed(rules: TimerRules = RULES, startIn: Phase = Phase.Action): Script =
    game(seats = 3, startIn = startIn).apply {
        now = START
        act { setTimer(rules) }
    }

private fun Script.at(millis: Long) = apply { now = START + millis }

private fun Script.shown(millis: Long): Countdown = state.countdown(START + millis)!!

private fun Script.bankOf(seat: orrery.game.SeatId, millis: Long) = state.bank(seat, START + millis)

private fun Script.allowance(millis: Long): Long = shown(millis).allowance

private fun Script.whose(millis: Long): Pair<DecisionKind, SeatId?> = shown(millis).decision.let { it.kind to it.seat }

/** A game of three on the cards 1 and 4 (Anna), 2 and 5 (Ben), 3 and 6 (Cleo); Anna begins at [START]. */
private fun withCards(): Script = game(seats = 3, startIn = Phase.Strategy).apply {
    pick(1, 2, 3, 4, 5, 6)
    startActionPhase()
    now = START
    act { setTimer(RULES) }
}

/** A game of three with an agenda open since [START]; Ben votes first, then Cleo, then Anna the speaker. */
private fun voting(rules: TimerRules = RULES): Script = game(seats = 3).apply {
    act { listOf(PhaseEntered(Phase.Agenda)) }
    act { setTimer(rules) }
    now = START
    act { openAgenda() }
}

private fun Script.vote(seat: SeatId, choice: Choice = Choice.For, votes: Int = 1) =
    act { castVote(choice, votes, seat) }

class TimerTest {
    @Test
    fun `without a timer nothing counts down`() {
        val play = game(seats = 3)
        assertNull(play.state.countdown(play.now + MINUTE))
        assertNull(play.state.bank(ANNA, play.now))
    }

    @Test
    fun `a turn uses its allowance, then the bank, then runs over`() {
        val play = timed()
        assertEquals(4 * MINUTE, play.shown(MINUTE).left)
        assertEquals(10 * MINUTE, play.bankOf(ANNA, MINUTE))
        play.shown(7 * MINUTE).let {
            assertEquals(ANNA, it.decision.seat)
            assertEquals(0, it.allowance)
            assertEquals(8 * MINUTE, it.left)
        }
        assertEquals(0L to MINUTE, play.shown(16 * MINUTE).let { it.left to it.over })
    }

    @Test
    fun `the next turn has a whole allowance, and the bank stays used`() {
        val play = timed()
        play.at(7 * MINUTE).act { endTurn() }
        assertEquals(BEN, play.shown(7 * MINUTE).decision.seat)
        assertEquals(5 * MINUTE, play.shown(7 * MINUTE).left)
        assertEquals(8 * MINUTE, play.bankOf(ANNA, 9 * MINUTE))
    }

    @Test
    fun `an undo gives the turn back with the time it had left, and a redo the next one's`() {
        val play = timed()
        play.at(2 * MINUTE).act { endTurn() }
        play.at(3 * MINUTE).undo()
        assertEquals(ANNA to 3 * MINUTE, play.shown(3 * MINUTE).let { it.decision.seat to it.left })
        assertEquals(2 * MINUTE, play.shown(4 * MINUTE).left)
        play.at(6 * MINUTE).redo()
        assertEquals(BEN to 4 * MINUTE, play.shown(6 * MINUTE).let { it.decision.seat to it.left })
    }

    @Test
    fun `undoing what did not move the turn on gives no time back`() {
        val play = timed()
        play.at(MINUTE).act { adjustPoints(BEN, 1) }
        play.at(3 * MINUTE).undo()
        assertEquals(2 * MINUTE, play.shown(3 * MINUTE).left)
        play.at(4 * MINUTE).redo()
        assertEquals(MINUTE, play.shown(4 * MINUTE).left)
    }

    @Test
    fun `a pause stands still`() {
        val play = timed()
        play.at(MINUTE).act { pauseClock() }
        assertEquals(4 * MINUTE, play.shown(30 * MINUTE).left)
        play.at(30 * MINUTE).act { resumeClock() }
        assertEquals(3 * MINUTE + 50 * SECOND, play.shown(30 * MINUTE + 10 * SECOND).left)
    }

    @Test
    fun `a strategy card is followed on one clock of the table, and takes from no bank`() {
        val play = game(seats = 3, startIn = Phase.Strategy).apply {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            now = START
            act { setTimer(RULES.copy(table = 0)) }
        }
        play.at(MINUTE).play(1)
        play.shown(4 * MINUTE).let {
            assertEquals(Decision(DecisionKind.Secondary, null, 1, 1), it.decision)
            assertEquals(0L to MINUTE, it.left to it.over)
        }
        play.at(4 * MINUTE).follow(BEN)
        assertEquals(MINUTE, play.shown(4 * MINUTE).over)
        play.at(4 * MINUTE).skip(CLEO)
        assertEquals(ANNA, play.shown(4 * MINUTE).decision.seat)
        assertEquals(4 * MINUTE, play.shown(4 * MINUTE).left)
        listOf(ANNA, BEN, CLEO).forEach { assertEquals(10 * MINUTE, play.bankOf(it, 4 * MINUTE)) }
    }

    @Test
    fun `a table may talk as long as it likes, and the first voter's bank is untouched`() {
        val play = game(seats = 3).apply {
            act { listOf(PhaseEntered(Phase.Agenda)) }
            act { setTimer(RULES) }
            now = START
            act { openAgenda() }
        }
        play.shown(30 * MINUTE).let {
            assertEquals(DecisionKind.Talk to null, it.decision.kind to it.decision.seat)
            assertEquals(25 * MINUTE, it.over)
        }
        play.at(30 * MINUTE).act { castVote(Choice.For, 1, BEN) }
        assertEquals(10 * MINUTE, play.bankOf(BEN, 30 * MINUTE))
        play.shown(30 * MINUTE).let {
            assertEquals(CLEO, it.decision.seat)
            assertEquals(2 * MINUTE, it.allowance)
        }
    }

    @Test
    fun `in a round of the taps the app has anyway each bank pays for its own seat's time`() {
        val play = game(seats = 3, startIn = Phase.Strategy).apply {
            now = START
            act { setTimer(RULES) }
        }
        fun after(minutes: Long, command: Command) {
            // The script's own second between two records is taken back.
            play.now += minutes * MINUTE - SECOND
            play.act(command)
        }
        val card = { initiative: Int ->
            play.state.setup.ruleset.strategyCards().first { it.initiative == initiative }.id
        }
        after(0) { pick(card(1)) }
        // Ben takes three minutes for a pick: one from the bank.
        after(3) { pick(card(2)) }
        (3..6).forEach { after(0) { pick(card(it)) } }
        after(0) { startActionPhase() }
        after(0) { play(card(1)) }
        after(20) { closeSecondaries() }
        after(1) { endTurn() }
        // Ben's turn takes seven minutes: two from the bank.
        after(7) { endTurn() }
        after(1) { endTurn() }
        repeat(3) { after(0) { pass() } }
        after(30) { finishStatus(Phase.Agenda) }
        after(0) { openAgenda() }
        after(30) { castVote(Choice.For, 1, BEN) }
        // Cleo takes three minutes to vote: one from the bank.
        after(3) { castVote(Choice.Against, 2, CLEO) }
        after(0) { castVote(Choice.Against, 1, ANNA) }
        after(10) { resolveAgenda(Choice.For) }
        after(10) { nextRound() }
        assertEquals(Phase.Strategy, play.state.round.phase)
        val banks = listOf(ANNA, BEN, CLEO).map { play.state.bank(it, play.now) }
        assertEquals(listOf(10 * MINUTE, 7 * MINUTE, 9 * MINUTE), banks)
    }

    @Test
    fun `picks have a time to choose, each of its own`() {
        val play = game(seats = 3, startIn = Phase.Strategy).apply {
            now = START
            act { setTimer(RULES) }
        }
        assertEquals(DecisionKind.Pick to ANNA, play.whose(0))
        play.at(3 * MINUTE).pick(1)
        assertEquals(9 * MINUTE, play.bankOf(ANNA, 3 * MINUTE))
        assertEquals(DecisionKind.Pick to BEN, play.whose(3 * MINUTE))
        assertEquals(2 * MINUTE, play.allowance(3 * MINUTE))
        play.at(4 * MINUTE).pick(2)
        play.pick(3)
        // Anna again, with her second card.
        play.at(4 * MINUTE).pick(4)
        assertEquals(DecisionKind.Pick to BEN, play.whose(4 * MINUTE))
        assertEquals(2 * MINUTE, play.allowance(4 * MINUTE))
    }

    @Test
    fun `naming the speaker is still the time of who played the card`() {
        val play = withCards()
        play.at(MINUTE).endTurn()
        play.at(MINUTE).endTurn()
        play.at(2 * MINUTE).play(3)
        assertEquals(DecisionKind.Turn to CLEO, play.whose(2 * MINUTE))
        play.at(3 * MINUTE).act { giveSpeaker(BEN) }
        assertEquals(DecisionKind.Secondary to null, play.whose(3 * MINUTE))
        play.at(4 * MINUTE).everyonesDone()
        assertEquals(3 * MINUTE, play.shown(4 * MINUTE).left)
    }

    @Test
    fun `without a table time there is no talk and no status clock`() {
        val play = voting(RULES.copy(table = 0))
        assertNull(play.state.countdown(START + MINUTE))
        play.at(MINUTE).vote(BEN)
        assertEquals(DecisionKind.Vote to CLEO, play.whose(MINUTE))
        play.act { listOf(PhaseEntered(Phase.Status)) }
        assertNull(play.state.countdown(START + 3 * MINUTE))
        assertEquals(emptyList(), play.state.restartDecision(Decision(DecisionKind.Status, null, 1, 0)))
    }

    @Test
    fun `a tie is the speaker's`() {
        val play = voting()
        play.at(0).vote(BEN, Choice.For)
        play.vote(CLEO, Choice.Against)
        play.at(MINUTE).act { abstain(ANNA) }
        assertEquals(DecisionKind.Tie to ANNA, play.whose(MINUTE))
        assertEquals(MINUTE, play.allowance(2 * MINUTE))
        play.at(4 * MINUTE).act { resolveAgenda(Choice.For) }
        assertEquals(9 * MINUTE, play.bankOf(ANNA, 4 * MINUTE))
        assertNull(play.state.countdown(START + 4 * MINUTE))
    }

    @Test
    fun `the steps of the status phase run on the table's clock, and the reveal on none`() {
        val play = timed()
        play.act { listOf(PhaseEntered(Phase.Status)) }
        val now = play.now - START
        assertEquals(DecisionKind.Status to null, play.whose(now))
        assertEquals(0L, play.shown(now + 6 * MINUTE).left)
        assertEquals(10 * MINUTE, play.bankOf(ANNA, now + 6 * MINUTE))
        play.act { finishStep(StatusStep.ScoreObjectives) }
        assertNull(play.state.countdown(play.now))
    }

    @Test
    fun `an elimination in a turn gives the next seat a whole turn`() {
        val play = timed()
        play.at(6 * MINUTE).act { setEliminated(ANNA, true) }
        assertEquals(DecisionKind.Turn to BEN, play.whose(6 * MINUTE))
        assertEquals(5 * MINUTE, play.allowance(6 * MINUTE))
        play.at(7 * MINUTE).undo()
        assertEquals(0L to 9 * MINUTE, play.shown(7 * MINUTE).let { it.allowance to it.bank })
    }

    @Test
    fun `a pause that has ended stays uncounted when it goes along with the act before it`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(2 * MINUTE).act { pauseClock() }
        play.at(20 * MINUTE).act { resumeClock() }
        play.at(21 * MINUTE).undo(play.log.undoSteps)
        assertEquals(ANNA to 4 * MINUTE, play.shown(21 * MINUTE).let { it.decision.seat to it.left })
        play.at(22 * MINUTE).redo()
        // Ben had had a minute before the pause and one after it.
        assertEquals(BEN to 3 * MINUTE, play.shown(22 * MINUTE).let { it.decision.seat to it.left })
        assertFalse(play.log.canRedo)
    }

    @Test
    fun `an undone pause stays uncounted`() {
        val play = timed()
        play.at(MINUTE).act { pauseClock() }
        play.at(20 * MINUTE).undo()
        assertEquals(3 * MINUTE, play.allowance(21 * MINUTE))
        // The minute after the undo was not paused, and counts.
        play.at(21 * MINUTE).redo()
        assertEquals(3 * MINUTE, play.allowance(30 * MINUTE))
    }

    @Test
    fun `time left out gives the bank back exactly`() {
        val play = timed()
        play.at(12 * MINUTE).act { leaveOutAway(11 * MINUTE, clock.lastAt) }
        assertEquals(10 * MINUTE, play.bankOf(ANNA, 12 * MINUTE))
        assertEquals(4 * MINUTE, play.allowance(12 * MINUTE))
    }

    @Test
    fun `the timer switched off and on goes on where it was, and other rules keep what was used`() {
        val play = timed()
        play.at(7 * MINUTE).act { setTimer(null) }
        assertNull(play.state.countdown(START + 8 * MINUTE))
        assertEquals(8 * MINUTE, play.bankOf(ANNA, 8 * MINUTE))
        play.at(20 * MINUTE).act { setTimer(RULES) }
        assertEquals(8 * MINUTE, play.shown(20 * MINUTE).left)
        play.at(20 * MINUTE).act { setTimer(RULES.copy(turn = 10 * MINUTE, bank = 15 * MINUTE)) }
        assertEquals(5 * MINUTE to 13 * MINUTE, play.shown(20 * MINUTE).let { it.allowance to it.bank })
    }

    @Test
    fun `a timer switched on in the middle of a turn counts from there`() {
        val play = game(seats = 3).apply { now = START + 30 * MINUTE }
        play.act { setTimer(RULES) }
        assertEquals(4 * MINUTE, play.allowance(31 * MINUTE))
    }

    @Test
    fun `a bank taken below nothing is empty, and a top up fills it from there`() {
        val play = timed()
        play.act { changeBank(BEN, -60 * MINUTE) }
        assertEquals(0L, play.bankOf(BEN, 0))
        assertEquals(emptyList(), play.state.changeBank(BEN, -MINUTE))
        play.act { topUpBanks(MINUTE) }
        assertEquals(MINUTE, play.bankOf(BEN, 0))
    }

    @Test
    fun `a decision started again has its allowance and its bank back`() {
        val play = timed()
        play.at(7 * MINUTE).act { restartDecision(countdown(clock.lastAt!!)!!.decision) }
        assertEquals(5 * MINUTE to 10 * MINUTE, play.shown(7 * MINUTE).let { it.allowance to it.bank })
    }

    @Test
    fun `every new round tops up the banks, from the status phase too`() {
        val rules = RULES.copy(roundBonus = MINUTE)
        val play = timed(rules)
        play.everyonePasses()
        play.nextRound()
        assertEquals(11 * MINUTE, play.bankOf(ANNA, play.now - START))
        play.startActionPhase()
        play.everyonePasses()
        play.act { finishStatus(Phase.Strategy) }
        assertEquals(12 * MINUTE, play.bankOf(ANNA, play.now - START))
        play.startActionPhase()
        play.everyonePasses()
        play.act { finishStatus(Phase.Agenda) }
        assertEquals(12 * MINUTE, play.bankOf(ANNA, play.now - START))
    }

    @Test
    fun `a game opened again goes on counting from its last act`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(2 * MINUTE).undo()
        val reopened = fold(CATALOG, GameLog(play.log.records))
        assertEquals(play.state, reopened)
        assertEquals(3 * MINUTE, reopened.countdown(START + 3 * MINUTE)!!.allowance)
    }

    @Test
    fun `a rewind over several turns gives each its time back`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(3 * MINUTE).endTurn()
        play.at(6 * MINUTE).endTurn()
        play.at(10 * MINUTE).undo(3)
        assertEquals(4 * MINUTE, play.allowance(10 * MINUTE))
        play.at(11 * MINUTE).redo()
        // Ben had had two minutes when the turn moved on.
        assertEquals(DecisionKind.Turn to BEN, play.whose(11 * MINUTE))
        assertEquals(3 * MINUTE, play.allowance(11 * MINUTE))
        // The minute before the redo was Anna's, and stays hers.
        play.at(12 * MINUTE).undo()
        assertEquals(3 * MINUTE, play.allowance(12 * MINUTE))
        play.at(13 * MINUTE).redo()
        play.at(13 * MINUTE).redo()
        assertEquals(DecisionKind.Turn to CLEO, play.whose(13 * MINUTE))
        assertEquals(2 * MINUTE, play.allowance(13 * MINUTE))
        play.at(14 * MINUTE).redo()
        assertEquals(DecisionKind.Turn to ANNA, play.whose(14 * MINUTE))
        // Her second turn had run for four minutes at the first undo.
        assertEquals(MINUTE, play.allowance(14 * MINUTE))
    }

    @Test
    fun `the last follower's answer undone gives the card player's turn back as it was`() {
        val play = withCards()
        play.at(MINUTE).play(1)
        play.at(2 * MINUTE).follow(BEN)
        play.at(2 * MINUTE).follow(CLEO)
        play.at(3 * MINUTE).undo()
        assertEquals(MINUTE, play.allowance(3 * MINUTE))
        play.at(4 * MINUTE).redo()
        // Three minutes: one before the card, one until the undo.
        assertEquals(DecisionKind.Turn to ANNA, play.whose(4 * MINUTE))
        assertEquals(3 * MINUTE, play.allowance(4 * MINUTE))
    }

    @Test
    fun `a device clock that went back takes no time and gives none`() {
        val play = timed()
        play.at(2 * MINUTE).endTurn()
        assertEquals(5 * MINUTE, play.allowance(MINUTE))
        play.at(MINUTE).undo()
        assertEquals(2 * MINUTE, play.allowance(2 * MINUTE))
        play.at(0).endTurn()
        assertEquals(5 * MINUTE to 10 * MINUTE, play.shown(0).let { it.allowance to it.bank })
    }

    @Test
    fun `undoing a correction that moved nothing gives no time back`() {
        val play = voting()
        play.at(0).vote(BEN)
        play.at(MINUTE).act { changeVote(Choice.Against, 2, BEN) }
        play.at(MINUTE + 30 * SECOND).act { playRider(ANNA, Choice.For, false) }
        play.at(2 * MINUTE).undo(2)
        assertEquals(DecisionKind.Vote to CLEO, play.whose(2 * MINUTE))
        assertEquals(0L, play.allowance(2 * MINUTE))
        play.at(2 * MINUTE).redo()
        assertEquals(0L, play.allowance(2 * MINUTE))
    }

    @Test
    fun `an answer undone leaves the table's clock running`() {
        val play = withCards()
        play.at(0).play(1)
        play.at(MINUTE).follow(BEN)
        play.at(90 * SECOND).undo()
        assertEquals(30 * SECOND, play.allowance(90 * SECOND))
    }

    @Test
    fun `an end of the game undone gives no time back`() {
        val play = timed()
        play.at(MINUTE).act { endGame(BEN) }
        play.at(10 * MINUTE).undo()
        assertEquals(4 * MINUTE, play.allowance(10 * MINUTE))
    }

    @Test
    fun `a redo after an act of the clock gives no time back either`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(4 * MINUTE).undo()
        play.at(4 * MINUTE).act { changeBank(BEN, MINUTE) }
        play.at(5 * MINUTE).redo()
        // Ben had had three minutes.
        assertEquals(DecisionKind.Turn to BEN, play.whose(5 * MINUTE))
        assertEquals(2 * MINUTE, play.allowance(5 * MINUTE))
        play.at(6 * MINUTE).undo()
        assertEquals(3 * MINUTE, play.allowance(6 * MINUTE))
        play.at(7 * MINUTE).redo()
        assertEquals(MINUTE, play.allowance(7 * MINUTE))
    }

    @Test
    fun `several redos after an act of the clock keep each seat's time`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(3 * MINUTE).endTurn()
        play.at(6 * MINUTE).undo(2)
        play.at(6 * MINUTE).act { pauseClock() }
        play.at(9 * MINUTE).redo()
        assertEquals(3 * MINUTE, play.allowance(9 * MINUTE))
        play.at(10 * MINUTE).redo()
        assertEquals(DecisionKind.Turn to CLEO, play.whose(10 * MINUTE))
        assertEquals(2 * MINUTE, play.allowance(10 * MINUTE))
        // Ben's two minutes, and the one until the second redo.
        play.at(11 * MINUTE).undo()
        assertEquals(2 * MINUTE, play.allowance(11 * MINUTE))
    }

    @Test
    fun `time left out after an undo takes off no time twice`() {
        val play = timed()
        play.at(2 * MINUTE).endTurn()
        play.at(32 * MINUTE).undo()
        // Nobody had tapped for 32 minutes, 30 of which the undo has given back already.
        play.at(32 * MINUTE).act { leaveOutAway(30 * MINUTE, clock.lastAt) }
        assertEquals(3 * MINUTE, play.allowance(32 * MINUTE))
    }

    @Test
    fun `a second card of the same turn is followed with a whole time`() {
        val play = withCards()
        play.at(0).play(1)
        play.at(MINUTE).everyonesDone()
        play.at(MINUTE).play(4)
        assertEquals(2 * MINUTE, play.allowance(MINUTE))
    }

    @Test
    fun `a smaller bank and then the old one again gains nobody time`() {
        val play = timed()
        play.at(13 * MINUTE).endTurn()
        assertEquals(2 * MINUTE, play.bankOf(ANNA, 13 * MINUTE))
        play.act { setTimer(RULES.copy(bank = 5 * MINUTE)) }
        assertEquals(0L, play.bankOf(ANNA, 13 * MINUTE))
        play.act { setTimer(RULES) }
        assertEquals(2 * MINUTE, play.bankOf(ANNA, 13 * MINUTE))
    }

    @Test
    fun `a decision started again under a smaller bank gives back no more than that bank`() {
        val play = timed()
        play.at(13 * MINUTE).act { setTimer(RULES.copy(bank = 5 * MINUTE)) }
        play.at(13 * MINUTE).act { restartDecision(countdown(clock.lastAt!!)!!.decision) }
        assertEquals(5 * MINUTE, play.bankOf(ANNA, 13 * MINUTE))
    }

    @Test
    fun `an act redone much later leaves the time since the undo with who had the move`() {
        val play = timed()
        play.at(6 * MINUTE).act { endTurn() }
        play.at(6 * MINUTE).undo()
        play.at(20 * MINUTE).redo()
        assertEquals(0L, play.bankOf(ANNA, 20 * MINUTE))
        assertEquals(5 * MINUTE, play.allowance(20 * MINUTE))
    }

    @Test
    fun `redos around an act of the clock lose nobody's time`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(3 * MINUTE).endTurn()
        play.at(3 * MINUTE).undo(2)
        play.at(3 * MINUTE).act { changeBank(CLEO, MINUTE) }
        play.at(3 * MINUTE).redo()
        play.at(18 * MINUTE).redo()
        // Ben has had 2 minutes before the undo and 15 after the first redo.
        assertEquals(DecisionKind.Turn to CLEO, play.whose(18 * MINUTE))
        assertEquals(0L, play.bankOf(BEN, 18 * MINUTE))
    }

    @Test
    fun `undoing a resume gives nothing back`() {
        val play = timed()
        play.at(MINUTE).act { pauseClock() }
        play.at(10 * MINUTE).act { resumeClock() }
        play.at(18 * MINUTE).undo()
        assertEquals(true, play.state.clock.paused)
        assertEquals(0L to 6 * MINUTE, play.shown(30 * MINUTE).let { it.allowance to it.bank })
    }

    @Test
    fun `the time the timer was off is not charged when that is undone`() {
        val play = timed()
        play.at(7 * MINUTE).act { setTimer(null) }
        play.at(20 * MINUTE).undo()
        assertEquals(8 * MINUTE, play.bankOf(ANNA, 20 * MINUTE))
        play.at(25 * MINUTE).redo()
        play.at(30 * MINUTE).undo()
        assertEquals(3 * MINUTE, play.bankOf(ANNA, 30 * MINUTE))
    }

    @Test
    fun `a device clock set back before an undo gives no time`() {
        val play = timed()
        play.at(10 * MINUTE).endTurn()
        play.at(5 * MINUTE).undo()
        assertEquals(5 * MINUTE, play.bankOf(ANNA, 5 * MINUTE))
    }

    @Test
    fun `time left out and redone after an act of the clock comes off once`() {
        val play = timed()
        play.at(MINUTE).endTurn()
        play.at(12 * MINUTE).act { leaveOutAway(10 * MINUTE, clock.lastAt) }
        play.at(13 * MINUTE).undo(2)
        play.at(13 * MINUTE).act { changeBank(CLEO, MINUTE) }
        play.at(13 * MINUTE).redo()
        play.at(20 * MINUTE).redo()
        // Nine minutes of Ben's: five his allowance, four from the bank.
        assertEquals(DecisionKind.Turn to BEN, play.whose(20 * MINUTE))
        assertEquals(6 * MINUTE, play.bankOf(BEN, 20 * MINUTE))
    }

    @Test
    fun `undoing time left out charges it to the timer, though a pause since goes along`() {
        val play = timed()
        play.at(MINUTE).act { adjustPoints(BEN, 1) }
        play.at(11 * MINUTE).act { leaveOutAway(10 * MINUTE, clock.lastAt) }
        play.at(12 * MINUTE).act { pauseClock() }
        play.at(20 * MINUTE).act { resumeClock() }
        play.at(20 * MINUTE).tapUndo()
        assertEquals(3 * MINUTE, play.bankOf(ANNA, 20 * MINUTE))
        play.at(20 * MINUTE).tapRedo()
        assertEquals(3 * MINUTE, play.allowance(20 * MINUTE))
        assertEquals(10 * MINUTE, play.bankOf(ANNA, 20 * MINUTE))
    }

    @Test
    fun `time left out stays out of the timer after a rewind past it`() {
        val play = timed()
        play.at(MINUTE).act { adjustPoints(BEN, 1) }
        play.at(12 * MINUTE).act { leaveOutAway(10 * MINUTE, clock.lastAt) }
        play.at(12 * MINUTE).endTurn()
        play.at(12 * MINUTE).undo(2)
        assertEquals(3 * MINUTE, play.allowance(12 * MINUTE))
        play.at(12 * MINUTE).redo()
        assertEquals(3 * MINUTE, play.allowance(12 * MINUTE))
    }

    @Test
    fun `a question about time away that is out of date leaves nothing out`() {
        val play = timed()
        val asked = play.state.clock.lastAt
        play.at(12 * MINUTE).endTurn()
        assertEquals(emptyList(), play.state.leaveOutAway(12 * MINUTE, asked))
    }

    @Test
    fun `rounds gone by are kept as sums only`() {
        val play = timed()
        play.at(12 * MINUTE).endTurn()
        play.everyonePasses()
        play.nextRound()
        play.startActionPhase()
        play.at(20 * MINUTE).endTurn()
        val timer = play.state.clock.timer
        assertEquals(setOf(2), timer.spent.keys.map { it.round }.toSet())
        assertEquals(7 * MINUTE, timer.earlier.getValue(ANNA).fromBank)
    }

    @Test
    fun `time left out comes off what the latest act added, not off what was over before`() {
        val play = timed()
        play.at(18 * MINUTE).act { changeBank(ANNA, 5 * MINUTE) }
        play.at(48 * MINUTE).act { leaveOutAway(30 * MINUTE, clock.lastAt) }
        assertEquals(5 * MINUTE to 3 * MINUTE, play.shown(48 * MINUTE).let { it.bank to it.over })
    }

    @Test
    fun `a redo with the device clock set back takes no time twice`() {
        val play = timed()
        play.at(10 * MINUTE).endTurn()
        play.at(5 * MINUTE).undo()
        play.at(5 * MINUTE).redo()
        assertEquals(5 * MINUTE, play.bankOf(ANNA, 5 * MINUTE))
    }

    @Test
    fun `time left out stays out when it is redone and undone once more`() {
        val play = timed()
        play.at(3 * MINUTE).act { adjustPoints(BEN, 1) }
        play.at(14 * MINUTE).act { leaveOutAway(10 * MINUTE, clock.lastAt) }
        play.at(15 * MINUTE).act { adjustPoints(BEN, 1) }
        play.at(16 * MINUTE).undo(2)
        play.at(16 * MINUTE).redo()
        play.at(16 * MINUTE).undo()
        // Six minutes of Anna's: five her allowance, one from the bank.
        assertEquals(9 * MINUTE, play.bankOf(ANNA, 16 * MINUTE))
    }
}
