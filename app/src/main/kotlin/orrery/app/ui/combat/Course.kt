package orrery.app.ui.combat

import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Salvo
import orrery.combat.Side

/** What the table looks at, and so what the dock offers. */
internal sealed interface Moment {
    data class Ready(val side: Side) : Moment

    /** The dice of [side] have not come to rest. What they lead to must not show anywhere yet. */
    data class Rolling(val side: Side) : Moment

    data class Hit(val side: Side, val hits: Int) : Moment

    data class Over(val ending: Ending) : Moment
}

/**
 * A battle as it is played: every state it has been through, the last one [now].
 *
 * @param fast whether a round is only its result, without dice
 * @param forward whether an act led here, and not a step back: the dice of the past do not tumble again
 */
data class Course(private val states: List<Fight>, val fast: Boolean = false, internal val forward: Boolean = true) {
    constructor(fight: Fight) : this(listOf(fight))

    val now: Fight get() = states.last()

    val canStepBack: Boolean get() = states.size > 1

    /** [commands] as one act, which one step back undoes. */
    fun act(vararg commands: FightCommand): Course = to(commands.fold(now, Fight::perform))

    private fun to(next: Fight): Course = if (next == now) this else copy(states = states + next, forward = true)

    /** What is left of the round's rolls, as one act. */
    fun rollRound(): Course = act(*Side.entries.map { FightCommand.Roll(now.round, it) }.toTypedArray())

    fun stepBack(): Course = if (canStepBack) copy(states = states.dropLast(1), forward = false) else this

    /** The same fleets again. What was fought is a step back away. */
    fun again(seed: Long): Course = to(states.first().copy(seed = seed))

    /** The dice of [side] on the table. They lie there until the next round's first roll. */
    fun salvo(side: Side): Salvo? {
        val round = now.salvos.lastOrNull()?.round
        return now.salvos.lastOrNull { it.side == side && it.round == round }
    }

    /** [rolling] says whose dice still tumble. */
    internal fun moment(rolling: Side?): Moment {
        val ending = now.ending
        return when {
            rolling != null -> Moment.Rolling(rolling)

            ending != null -> Moment.Over(ending)

            else -> when (val step = checkNotNull(now.step)) {
                is FightStep.TakeHits -> Moment.Hit(step.side, step.hits)
                is FightStep.Roll -> Moment.Ready(step.side)
                is FightStep.Window -> error("A window is never waited for: ${step.window}")
            }
        }
    }

    /** The round to be named at this [moment]: the one of the dice while they tumble, though the battle is ahead. */
    internal fun round(moment: Moment): Int = if (moment is Moment.Rolling) now.salvos.last().round else now.round
}
