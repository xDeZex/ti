package orrery.app.ui.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.HitChanges
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.changeable
import orrery.combat.hitChanges
import orrery.combat.isOptional
import orrery.combat.rollType

/** What the table looks at, and so what the dock offers. */
internal sealed interface Moment {
    data class Ready(val due: FightStep.Roll) : Moment {
        val side: Side get() = due.side
        val roll: RollType get() = due.roll
    }

    /** The dice of [side] have not come to rest. What they lead to must not show anywhere yet. */
    data class Rolling(val side: Side) : Moment

    data class Hit(val due: FightStep.TakeHits) : Moment {
        val side: Side get() = due.side
        val hits: Int get() = due.hits
    }

    /** The owner of an ability says which ships it works on. */
    data class Choose(val due: FightStep.Choose) : Moment

    data class Over(val ending: Ending) : Moment
}

/** Whether an owner says which ship Assault Cannon takes. */
internal val Moment.isAssault: Boolean get() = this is Moment.Choose && due.effect == Aftermath.Assault

/** What one step back undoes. */
@Serializable
internal sealed interface CourseAct {
    /** What was done with one tap. */
    @Serializable
    @SerialName("commands")
    data class Commands(val commands: List<FightCommand>) : CourseAct

    /** The same fleets again, with other dice. */
    @Serializable
    @SerialName("startOver")
    data class StartOver(val seed: Long) : CourseAct
}

/**
 * A battle as it is played: its [start] and the [acts] since. Every state it has been through follows from them.
 *
 * @param fast whether a round is only its result, without dice
 * @param forward whether an act led here, and not a step back or a restart: the dice of the past do not tumble again
 * @param from the state the first act was done in. It is the start, unless the acts before it are lost ([course])
 */
@ConsistentCopyVisibility
data class Course internal constructor(
    private val start: Fight,
    private val acts: List<CourseAct>,
    val fast: Boolean = false,
    internal val forward: Boolean = true,
    private val from: Fight = start,
) {
    constructor(fight: Fight) : this(fight, emptyList())

    val now: Fight = acts.fold(from) { fight, act ->
        when (act) {
            is CourseAct.Commands -> act.commands.fold(fight, Fight::perform)
            is CourseAct.StartOver -> start.copy(seed = act.seed)
        }
    }

    val canStepBack: Boolean get() = acts.isNotEmpty()

    /** What one step back undoes. */
    internal val lastAct: CourseAct? get() = acts.lastOrNull()

    /** [commands] as one act, which one step back undoes. */
    fun act(vararg commands: FightCommand): Course = then(CourseAct.Commands(commands.toList()))

    /** The same for commands that follow one from the other. Each is made for the state that the last one leads to. */
    internal fun actInTurn(commands: List<(Fight) -> FightCommand>): Course {
        val made = mutableListOf<FightCommand>()
        commands.fold(now) { fight, command -> fight.perform(command(fight).also { made += it }) }
        return act(*made.toTypedArray())
    }

    /** An act that changes nothing is none. */
    private fun then(act: CourseAct): Course = copy(acts = acts + act, forward = true).takeIf { it.now != now } ?: this

    /**
     * What is left of the round's rolls, as one act. A barrage is one of its own: what it did can still be changed by a
     * card, and only after it can a retreat be announced.
     */
    fun rollRound(): Course {
        val due = now.steps.filterIsInstance<FightStep.Roll>().filterNot { it.roll.isOptional }
        val barrage = due.filter { it.roll == RollType.AntiFighterBarrage }
        return actInTurn(barrage.ifEmpty { due }.map { roll -> { it.rolling(roll) } })
    }

    /** The same battle, whose rounds are only their results from now on, or have dice again. */
    fun inFast(fast: Boolean): Course = copy(fast = fast)

    fun stepBack(): Course = if (canStepBack) copy(acts = acts.dropLast(1), forward = false) else this

    /** What the last act led through, from the state before it to [now], which stands alone where nothing led to it. */
    internal fun lastStates(): List<Fight> = when (val last = acts.lastOrNull()) {
        is CourseAct.Commands -> last.commands.runningFold(stepBack().now, Fight::perform)
        is CourseAct.StartOver, null -> listOf(now)
    }

    /** The battle at each moment since the first act, the last one [now]. */
    internal fun states(): List<Fight> = acts.fold(listOf(from)) { states, act ->
        when (act) {
            is CourseAct.Commands -> states + act.commands.runningFold(states.last(), Fight::perform).drop(1)
            is CourseAct.StartOver -> states + start.copy(seed = act.seed)
        }
    }

    /** Without the names that were given to cards since the last act that did something to the battle. */
    internal fun beforeNames(): Course = copy(
        acts = acts.dropLastWhile { act ->
            act is CourseAct.Commands &&
                act.commands.all { it is FightCommand.Name }
        },
    )

    /** The same fleets again. What was fought is a step back away. */
    fun again(seed: Long): Course = then(CourseAct.StartOver(seed))

    /** The same without the fights before the last start over; null where there are none. */
    internal fun lastFight(): Course? {
        val place = acts.indexOfLast { it is CourseAct.StartOver }
        val again = acts.getOrNull(place) as? CourseAct.StartOver ?: return null
        val begun = start.copy(seed = again.seed)
        return copy(start = begun, acts = acts.drop(place + 1), from = begun)
    }

    /** The start and the acts since, null when these do not say all that happened. */
    internal fun origin(): Pair<Fight, List<CourseAct>>? = (start to acts).takeIf { from == start }

    /** The same battle, whatever each device makes of its dice. */
    internal fun isAs(other: Course): Boolean = start == other.start && from == other.from && acts == other.acts

    /** Of the same fleets and dice, however far each has come. */
    internal fun isSameFight(other: Course): Boolean = now.matchup == other.now.matchup && now.seed == other.now.seed

    /**
     * As it is shown where [before] was until now. Its dice tumble only if one act led here from there: what was missed
     * is past.
     */
    internal fun seenAfter(before: Course?): Course {
        // The fights before the last one may have been left behind on the way.
        val same = sequenceOf(before, before?.lastFight()).firstOrNull { it?.start == start }
        val fast = before?.takeIf { it.start.matchup == start.matchup }?.fast == true
        // What two did at once comes back as what is shown already: its dice may be tumbling, and go on.
        if (before != null && isAs(before)) return copy(fast = fast, forward = before.forward)
        return copy(fast = fast, forward = same != null && acts.dropLast(1) == same.acts && canStepBack)
    }

    /** To be written down; [course] reads it. */
    internal fun saved() = SavedCourse(
        now,
        start,
        courseJson.encodeToJsonElement(acts),
        from.takeIf {
            it != start
        },
        fast,
    )

    /** For a screen to go on from. Throws when the battle stands where no screen can show it. */
    internal fun checked(): Course = also { moment(rolling = null) }

    /** The dice of [side] on the table. They lie there until the first roll of another round or kind. */
    fun salvo(side: Side): Salvo? {
        val last = now.salvos.lastOrNull()
        return now.salvos.lastOrNull { it.side == side && it.round == last?.round && it.roll == last.roll }
    }

    /** [rolling] says whose dice still tumble. */
    internal fun moment(rolling: Side?): Moment {
        val ending = now.ending
        val choice = now.step as? FightStep.Choose
        return when {
            rolling != null -> Moment.Rolling(rolling)

            // At the end there may still be something to choose.
            choice != null -> Moment.Choose(choice)

            ending != null -> Moment.Over(ending)

            else -> when (val step = checkNotNull(now.step)) {
                is FightStep.TakeHits -> Moment.Hit(step)
                is FightStep.Roll -> Moment.Ready(step)
                is FightStep.Choose, is FightStep.Settle -> error("Never waited for here: $step")
                is FightStep.Window -> error("A window is never waited for: ${step.window}")
            }
        }
    }

    /** What is rolled at this [moment], or was last. */
    internal fun roll(moment: Moment): RollType = when {
        moment is Moment.Ready -> moment.roll
        moment.isAssault -> now.rollType
        else -> now.salvos.lastOrNull()?.roll ?: RollType.Combat
    }

    /** How it ended, once the dice that ended it lie. There may still be something to choose. */
    internal fun ending(moment: Moment): Ending? = now.ending.takeIf { moment !is Moment.Rolling }

    /** What was done to the hits of [side]'s dice that lie there, also once those are settled. */
    internal fun hitChanges(side: Side): HitChanges? {
        val salvo = salvo(side) ?: return null
        // One side's cannon or ambush is done with when the other's comes, but the dice still lie there.
        val last = if (now.changeable(side) == null && salvo.roll.isOptional) {
            states().lastOrNull { it.changeable(side) == salvo }
        } else {
            now
        }
        return last?.hitChanges(side)
    }

    /** The round to be named at this [moment]: the one of the dice while they tumble, though the battle is ahead. */
    internal fun round(moment: Moment): Int = if (moment is Moment.Rolling) now.salvos.last().round else now.round
}

/** Fields of another version are passed over: whether the battle is still the same shows when it is replayed. */
internal val courseJson = Json { ignoreUnknownKeys = true }

/**
 * A [Course] in its file. [now] is what the players saw, and so what counts: the rest serves stepping back and starting
 * over.
 *
 * @property acts read apart from the rest, since the battle can go on without them
 */
@Serializable
internal class SavedCourse(
    private val now: Fight,
    private val start: Fight,
    private val acts: JsonElement,
    private val from: Fight? = null,
    private val fast: Boolean = false,
) {
    /**
     * The course as it was. When this version cannot read the acts, or they lead to another state than [now], it goes
     * on from there without a step back.
     */
    fun course(): Course = (replayed() ?: Course(start, emptyList(), fast, forward = false, from = now)).checked()

    private fun replayed(): Course? = try {
        Course(start, courseJson.decodeFromJsonElement(acts), fast, forward = false, from = from ?: start)
            .takeIf { it.now == now }
    } catch (_: RuntimeException) { // SerializationException, or an act that this version's battle cannot take.
        null
    }
}
