package orrery.game.clock

import kotlinx.serialization.Serializable

/**
 * What the turn timer of one game allows, in milliseconds. It is saved in the game's file, so a new field needs a
 * default.
 *
 * @property turn for a turn; what is left of it at the turn's end is gone
 * @property choice for each strategy card pick and vote, and once for the whole table to follow a strategy card: the
 * followers decide side by side, so that takes from nobody's bank and only runs over
 * @property table for what else everyone does together: a stage of the status phase, and the talk on an agenda until
 * its first vote is recorded, so votes said aloud and entered later cost nobody. It takes from nobody's bank either; 0
 * leaves these moments without a clock
 * @property bank each seat's extra time for the whole game, which runs once an allowance is used up
 * @property roundBonus what each bank gets with every new round
 */
@Serializable
data class TimerRules(val turn: Long, val choice: Long, val table: Long, val bank: Long, val roundBonus: Long) {
    /** A damaged file may hold times no clock can be kept to. */
    internal fun sound() = TimerRules(turn.sound(), choice.sound(), table.sound(), bank.sound(), roundBonus.sound())

    internal fun allowance(decision: Decision): Long = when (decision.kind) {
        DecisionKind.Turn -> turn
        DecisionKind.Pick, DecisionKind.Secondary, DecisionKind.Vote, DecisionKind.Tie -> choice
        DecisionKind.Status, DecisionKind.Talk -> table
    }

    companion object {
        /** What is offered when the timer is first switched on. */
        val Default = TimerRules(
            turn = 5 * MINUTE,
            choice = 2 * MINUTE,
            table = 5 * MINUTE,
            bank = 10 * MINUTE,
            roundBonus = 0,
        )
    }
}

internal const val MINUTE = 60_000L

/** No bank holds more than a day. */
internal const val MOST_TIME = 24 * 60 * MINUTE

internal fun Long.sound(): Long = coerceIn(0, MOST_TIME)
