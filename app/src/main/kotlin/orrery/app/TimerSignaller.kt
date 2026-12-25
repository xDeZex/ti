package orrery.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import orrery.game.clock.Countdown
import orrery.game.clock.DecisionKind
import orrery.game.clock.TimerSignal
import orrery.game.clock.countdown
import orrery.game.clock.timerSignal
import orrery.game.log.GameState
import orrery.game.round.secondariesOwed

/** A signal due this soon after a call is waited for, to be felt in its place. */
private const val SOON = 1_000L

/** As long as the longest signal, and longer than [SOON], as signals come a little late. */
private const val TOGETHER = 1_200L

/**
 * The turn timer's signals on this device: those that concern somebody who plays on it, and all of them on the shared
 * table and on a device alone. A signal and a [Call] that come together are felt as one, the signal, which says more.
 */
internal class TimerSignaller(private val app: AppState, private val claims: StateFlow<Claims>) {
    private var feltAt: Long? = null

    /** What became due here between the two looks at [game]. */
    fun signal(game: GameState, before: Countdown?, after: Countdown?): TimerSignal? =
        game.timerSignal(before, after)?.takeIf { after != null && concerns(game, after) }

    /** The limit that was passed between the two while nobody could be told. */
    fun missed(game: GameState, before: Countdown?, after: Countdown?): TimerSignal? {
        val passed = signal(game, before, after)
        val ranOut = passed != null && before != null && before.allowance > 0 && after?.allowance == 0L
        return passed.takeIf { it == TimerSignal.BankEmpty } ?: TimerSignal.Over.takeIf { ranOut }
    }

    /** What the whole table decides concerns everyone, but a strategy card only those who have not answered it. */
    private fun concerns(game: GameState, countdown: Countdown): Boolean {
        val decision = countdown.decision
        val seats = decision.seat?.let(::listOf)
            ?: game.secondariesOwed().takeIf { decision.kind == DecisionKind.Secondary }
            ?: return true
        return seats.any(claims.value::concerns)
    }

    fun call(signal: TimerSignal) {
        val how = app.timerSignals
        app.alarm.call(signal, how)
        if (how.vibration) feltAt = app.clock.now()
    }

    /** Whether a call now need not be felt, because a signal has just been or is about to be, which is waited for. */
    suspend fun takesOver(): Boolean {
        if (isNear()) delay(TOGETHER)
        val felt = feltAt ?: return false
        return app.clock.now() - felt in 0..TOGETHER
    }

    private fun isNear(): Boolean {
        val game = app.session.state.value?.takeUnless { it.readOnly }?.game ?: return false
        val now = app.clock.now()
        return app.timerSignals.vibration && signal(game, game.countdown(now), game.countdown(now + SOON)) != null
    }
}
