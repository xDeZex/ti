package orrery.game.clock

import orrery.game.log.GameState

/** What the turn timer calls out, the weakest first. */
enum class TimerSignal {
    /** The allowance is nearly over. */
    Nearly,

    /** The allowance is over: the bank begins, or without one the time is up. */
    Over,

    /** One minute is left in the bank. */
    BankLow,

    /** The bank is empty. */
    BankEmpty,
}

private const val WARNING = 30_000L

/** For an allowance of a minute or less, which half a minute would warn of too early. */
private const val SHORT_WARNING = 10_000L
private const val SHORT_ALLOWANCE = MINUTE

/**
 * What became due as [before] turned into [after]: the countdown of this one state at an earlier and a later moment, so
 * that only time lies between them. One signal, the strongest, however much was passed.
 */
fun GameState.timerSignal(before: Countdown?, after: Countdown?): TimerSignal? {
    val rules = clock.timer.rules ?: return null
    if (before == null || after == null || before.decision != after.decision) return null
    val allowance = rules.allowance(before.decision)
    val warning = if (allowance > SHORT_ALLOWANCE) WARNING else SHORT_WARNING
    return when {
        before.bank > 0 && after.bank == 0L && after.allowance == 0L -> TimerSignal.BankEmpty
        before.bank > MINUTE && after.bank <= MINUTE -> TimerSignal.BankLow
        before.allowance > 0 && after.allowance == 0L -> TimerSignal.Over
        before.allowance > warning && after.allowance <= warning -> TimerSignal.Nearly
        else -> null
    }
}
