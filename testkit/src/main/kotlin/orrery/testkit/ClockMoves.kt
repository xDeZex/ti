package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextLong
import orrery.game.clock.Decision
import orrery.game.clock.DecisionKind
import orrery.game.clock.TimerRules
import orrery.game.clock.changeBank
import orrery.game.clock.countdown
import orrery.game.clock.leaveOutAway
import orrery.game.clock.pauseClock
import orrery.game.clock.restartDecision
import orrery.game.clock.resumeClock
import orrery.game.clock.setTimer
import orrery.game.clock.topUpBanks
import orrery.game.event.BankChanged
import orrery.game.event.BanksToppedUp
import orrery.game.event.ClockPaused
import orrery.game.event.ClockResumed
import orrery.game.event.DecisionRestarted
import orrery.game.event.TimeAway
import orrery.game.event.TimerSet

internal val clockMoves = Moves(
    sensible = listOf(
        { pauseClock() },
        { resumeClock() },
        { random -> leaveOutAway(someMillis(random), clock.lastAt) },
        { random -> setTimer(someRules(random).takeIf { random.nextInt(4) > 0 }) },
        { random -> changeBank(anySeat(random), someMillis(random)) },
        { random -> topUpBanks(someMillis(random)) },
        { _ -> countdown(clock.lastAt ?: 0)?.let { restartDecision(it.decision) }.orEmpty() },
        { random -> restartDecision(Decision(DecisionKind.Turn, anySeat(random), round.number, round.turnsEnded)) },
    ),
    senseless = listOf(
        { listOf(ClockPaused) },
        { listOf(ClockResumed) },
        { random -> listOf(TimeAway(someMillis(random), random.nextBoolean())) },
        { random -> listOf(TimerSet(strangeRules(random).takeIf { random.nextBoolean() })) },
        { random -> listOf(BankChanged(strangeSeat(random), anyMillis(random))) },
        { random -> listOf(BanksToppedUp(anyMillis(random))) },
        { random -> listOf(DecisionRestarted(strangeSeat(random).takeIf { random.nextBoolean() })) },
    ),
)

/** Around what lies between two records of a script; may be nothing or less. */
private fun someMillis(random: Random) = random.nextLong(-1_000L..5_000L)

private fun anyMillis(random: Random) =
    listOf(Long.MIN_VALUE, -1L, 0L, someMillis(random), Long.MAX_VALUE).random(random)

/** Short enough that a script uses allowances and banks up. */
private fun someRules(random: Random) = TimerRules(
    turn = random.nextLong(0L..5_000L),
    choice = random.nextLong(0L..3_000L),
    table = random.nextLong(0L..3_000L),
    bank = random.nextLong(0L..8_000L),
    roundBonus = random.nextLong(0L..2_000L),
)

private fun strangeRules(random: Random) =
    TimerRules(anyMillis(random), anyMillis(random), anyMillis(random), anyMillis(random), anyMillis(random))
