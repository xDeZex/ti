package orrery.game.clock

import orrery.game.SeatId

/** Where the time of one decision came from: its allowance ([own]), the seat's [bank], or neither ([over]). */
data class Spent(val own: Long = 0, val bank: Long = 0, val over: Long = 0) {
    val total: Long get() = own + bank + over

    operator fun minus(other: Spent) = Spent(own - other.own, bank - other.bank, over - other.over)

    /** The [millis] of it taken last: what was over, then the bank's share, then the allowance. */
    internal fun last(millis: Long): Spent {
        val over = millis.coerceIn(0, this.over)
        val bank = (millis - over).coerceIn(0, this.bank)
        return Spent((millis - over - bank).coerceIn(0, own), bank, over)
    }
}

/**
 * The turn timer, in milliseconds. Kept up only while there are [rules]; without them it stands still.
 *
 * @property granted the bank of the rules that [banks] already hold, so that another one adds only the difference
 * @property banks what each seat has left; never less than nothing
 * @property given what each seat was given by hand or with a round, less what was taken away; time never changes it
 * @property short what a seat has used beyond a bank made smaller since, which a bigger one covers first
 * @property spent the decisions of the latest round the timer has seen
 * @property earlier what the rounds before added up to, by seat
 * @property latest what the latest act added, so that time away can be taken off again
 * @property restarts how often a clock was started again
 */
data class TimerState(
    val rules: TimerRules? = null,
    val granted: Long = 0,
    val banks: Map<SeatId, Long> = emptyMap(),
    val given: Map<SeatId, Long> = emptyMap(),
    val short: Map<SeatId, Long> = emptyMap(),
    val spent: Map<Decision, Spent> = emptyMap(),
    val earlier: Map<SeatId, Tally> = emptyMap(),
    val latest: Charge? = null,
    val restarts: Int = 0,
)

/** What [decision] took with the latest act. */
data class Charge(val decision: Decision?, val spent: Spent)

/** What the timer has seen of one seat: its turns, and where its time came from beyond the allowances. */
data class Tally(
    val turns: Int = 0,
    val turnTime: Long = 0,
    val longestTurn: Long = 0,
    val fromBank: Long = 0,
    val over: Long = 0,
)

/** [earlier] with [spent] added. */
internal fun TimerState.tally(seat: SeatId): Tally {
    val own = spent.filterKeys { it.seat == seat }
    val turns = own.filterKeys { it.kind == DecisionKind.Turn }.values.map { it.total }
    val before = earlier[seat] ?: Tally()
    return Tally(
        turns = before.turns + turns.size,
        turnTime = before.turnTime + turns.sum(),
        longestTurn = maxOf(before.longestTurn, turns.maxOrNull() ?: 0),
        fromBank = before.fromBank + own.values.sumOf { it.bank },
        over = before.over + own.values.sumOf { it.over },
    )
}

/** Nothing comes back to a decision of a round gone by, so only its sums are kept. */
private fun TimerState.settled(round: Int): TimerState {
    if (spent.keys.none { it.round < round }) return this
    val seats = spent.keys.filter { it.round < round }.mapNotNull { it.seat }.distinct()
    val old = copy(spent = spent.filterKeys { it.round < round })
    return copy(spent = spent.filterKeys { it.round >= round }, earlier = earlier + seats.associateWith(old::tally))
}

/** The timer once [decision] has taken [millis] more. */
internal fun TimerState.charged(decision: Decision?, millis: Long): TimerState {
    // A moment of the table without an allowance has no clock.
    val timed = decision?.takeIf { it.seat != null || (rules?.allowance(it) ?: 0) > 0 }
    if (rules == null || timed == null || millis <= 0) return this
    val before = spent[timed] ?: Spent()
    val own = millis.coerceAtMost(allowanceLeft(timed))
    val left = timed.seat?.let(banks::get) ?: 0
    val bank = (millis - own).coerceAtMost(left)
    val after = Spent(before.own + own, before.bank + bank, before.over + millis - own - bank)
    return settled(timed.round).copy(
        spent = spent.filterKeys { it.round >= timed.round } + (timed to after),
        banks = if (timed.seat == null || bank == 0L) banks else banks + (timed.seat to left - bank),
    )
}

/** The timer with [back] of what [decision] has taken given back, its bank's share to the bank. */
private fun TimerState.refunded(decision: Decision?, back: Spent): TimerState {
    val taken = spent[decision]?.takeIf { rules != null && back.total > 0 } ?: return this
    val left = taken - back
    val timed = decision!!
    val cleared = copy(spent = if (left.total == 0L) spent - timed else spent + (timed to left))
    val seat = timed.seat ?: return cleared
    val covers = (short[seat] ?: 0).coerceAtMost(back.bank)
    val owes = (short[seat] ?: 0) - covers
    return cleared.copy(short = if (owes == 0L) short - seat else short + (seat to owes))
        .banking(listOf(seat), back.bank - covers)
}

/** [charged], or with negative [millis] refunded. */
internal fun TimerState.adjusted(decision: Decision?, millis: Long): TimerState =
    if (millis < 0) refunded(decision, (spent[decision] ?: Spent()).last(-millis)) else charged(decision, millis)

internal fun TimerState.allowanceLeft(decision: Decision): Long =
    ((rules?.allowance(decision) ?: 0) - (spent[decision]?.own ?: 0)).coerceAtLeast(0)

/** [charged], with a note of it for [without]. */
internal fun TimerState.taking(decision: Decision?, millis: Long): TimerState {
    val after = charged(decision, millis)
    val took = (after.spent[decision] ?: Spent()) - (spent[decision] ?: Spent())
    return after.copy(latest = Charge(decision, took).takeIf { took.total > 0 })
}

/** Takes up to [millis] of what the latest act added off again. */
internal fun TimerState.without(millis: Long): TimerState {
    val charge = latest ?: return this
    val off = charge.spent.last(millis)
    return refunded(charge.decision, off).copy(latest = charge.copy(spent = charge.spent - off))
}

/** Under other [rules], null for none. The banks keep what was used of them; off and on again changes nothing. */
internal fun TimerState.playing(rules: TimerRules?, seats: List<SeatId>): TimerState {
    if (rules == null) return copy(rules = null)
    val more = rules.bank - granted
    val left = seats.associateWith { (banks[it] ?: 0) - (short[it] ?: 0) + more }
    return copy(
        rules = rules,
        granted = rules.bank,
        banks = left.mapValues { it.value.sound() },
        short = left.filterValues { it < 0 }.mapValues { (-it.value).sound() },
    )
}

internal fun TimerState.banking(seats: List<SeatId>, millis: Long): TimerState =
    if (rules == null) this else copy(banks = banks + seats.map { it to ((banks[it] ?: 0) + millis).sound() })

/** [banking] as an act of its own, so that it counts as [TimerState.given]. */
internal fun TimerState.giving(seats: List<SeatId>, millis: Long): TimerState {
    val after = banking(seats, millis)
    val sums = seats.associateWith { (given[it] ?: 0) + (after.banks[it] ?: 0) - (banks[it] ?: 0) }
    return after.copy(given = (given + sums).filterValues { it != 0L })
}

/** All that [decision] has taken is given back, to the bank too. */
internal fun TimerState.afresh(decision: Decision): TimerState =
    refunded(decision, spent[decision] ?: Spent()).copy(restarts = restarts + 1)
