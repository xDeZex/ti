package orrery.sync

import kotlin.math.abs
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.clock.stepTimes
import orrery.game.event.GameEvent
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise
import orrery.game.score.meanTheSameAs

/** What a joined device has to do next, in this order. */
sealed interface GuestStep {
    data class Send(val message: ToHost) : GuestStep

    /**
     * The game is there: [missing] goes behind the [had] lines the file has, which is new when that is 0. If the file
     * went another way, [apart], they are the whole game and take its place. [battles]: the host shares the battle too.
     */
    data class Joined(
        val game: GameId,
        val had: Int,
        val missing: List<String>,
        val reign: Reign,
        val apart: Boolean = false,
        val battles: Boolean = false,
    ) : GuestStep

    /** Puts [lines] into the file as they are, and then shows what they say. */
    data class Add(val lines: List<String>) : GuestStep

    /** The host's time is this device's and [offset]. */
    data class Shift(val offset: Long) : GuestStep

    /** The host can be reached at [addresses], the likeliest first. */
    data class Reachable(val addresses: List<String>) : GuestStep

    /** The [seats] that other devices have claimed. */
    data class Claimed(val seats: Set<SeatId>) : GuestStep

    /** What the host says about the battle. */
    data class Battle(val said: String) : GuestStep

    /** A tap came to nothing. [Refusal.Stale] is that somebody else was faster. */
    data class Dropped(val why: Refusal) : GuestStep

    /** A second tap on a time came before the first one showed, which it was to add to, and came to nothing. */
    data object TooSoon : GuestStep

    /** The connection is of no more use. [protocol] is the host's, which with [newCode] shares on under another code. */
    data class Over(val why: Parting, val protocol: Int = PROTOCOL, val newCode: Boolean = false) : GuestStep
}

private const val MOST_TAPS = 32

/** An answer that took longer says too little about the time. */
private const val SLOWEST_ANSWER = 60_000L

/** How far beyond what their ways there and back explain two answers differ before a clock was set in between. */
private const val CLOCK_SLACK = 2_000L

/** Old answers go, so that a clock that runs differently or was set is followed. */
private const val ANSWERS_KEPT = 8

/** Epoch milliseconds up to here can be added and subtracted without a thought. */
private const val LAST_TIME = 1L shl 50

/**
 * A device that follows a host, for the length of one connection.
 *
 * @param saved the lines of a game's file on this device, none when it does not have the game
 * @param shares whether that file is of the game as it was shared, so that what it has beyond the host's is the game too.
 * What a device added after it left is not
 * @param game the game as it is shown now; null while it takes no acts
 */
class Guest(
    private val saved: (GameId) -> List<String>,
    private val shares: (GameId) -> Boolean = { false },
    private val game: () -> GameState?,
) {
    private sealed interface Stage {
        data class Called(val copy: Copy?) : Stage

        /** [arrived] holds the host's lines after the first [start]. */
        class CatchingUp(val welcome: Welcome, val start: Int) : Stage {
            val arrived = mutableListOf<String>()
            var characters = 0L

            /** The host has been sent the lines of this device up to here; 0 while it needs none. */
            var offered = 0

            /** What the host said of the game beside its lines, which counts once the game is joined. */
            val topics = mutableMapOf<String, Topic>()
        }

        data object Following : Stage

        data object Over : Stage
    }

    /** A tap, made when the game had [seen] lines. */
    private sealed interface Tap {
        val seen: Int

        class Act(
            override val seen: Int,
            val command: Command,
            val events: List<GameEvent>,
            val advice: List<Advice>,
        ) : Tap

        class Step(override val seen: Int, val wish: Wish) : Tap
    }

    private class Out(val proposal: Propose, val tap: Tap)

    private var stage: Stage = Stage.Called(null)
    private var lines = 0
    private var characters = 0L

    /** The last line that somebody else is behind, counted from 1. */
    private var lastOfOthers = 0
    private var othersBefore = 0

    private val waiting = ArrayDeque<Tap>()
    private var out: Out? = null
    private var nextId = 1
    private var newCode = false

    /** Round trip and offset of the last answers. */
    private val answers = ArrayDeque<Pair<Long, Long>>()

    /** So many taps are on their way to the host or wait for their turn; after the end nobody here knows of them. */
    val undecided: Int get() = waiting.size + if (out == null) 0 else 1

    /** The number of the tap that is on its way to the host. */
    val asked: Int? get() = out?.proposal?.id

    /** What this device has asked the host for and has no answer to yet. */
    val wish: Wish? get() = out?.proposal?.wish

    /**
     * The first message. [copy] is of the game to go on with, if there is one, [reign] the last known of it and [at]
     * where its host can be reached.
     */
    fun hello(copy: Copy?, reign: Reign?, at: List<String> = emptyList()): GuestStep {
        stage = Stage.Called(copy)
        return GuestStep.Send(Hello(PROTOCOL, copy, reign, at = at))
    }

    /** [message] is null when it could not be read; [now] is this device's own time when it came. */
    fun receive(message: ToGuest?, now: Long): List<GuestStep> {
        val stage = stage
        return when {
            stage == Stage.Over -> emptyList()
            message is Bye -> over(message.why, message.protocol)
            message is Welcome && stage is Stage.Called -> welcomed(message, stage.copy)
            message is Lines && stage is Stage.CatchingUp -> catchUp(stage, message)
            message is Declined && stage is Stage.CatchingUp && stage.offered > 0 -> join(stage)
            message is Topic && stage is Stage.CatchingUp && stage.offered > 0 -> later(stage, message)
            message is Lines && stage == Stage.Following -> added(message)
            message is Answer && stage == Stage.Following -> answered(message)
            message is Time && stage == Stage.Following -> timed(message, now)
            message is Topic && stage == Stage.Following -> told(message)
            else -> over(Parting.Unreadable)
        }
    }

    private fun told(topic: Topic): List<GuestStep> = when (topic.name) {
        ADDRESSES -> listOf(GuestStep.Reachable(topic.addresses()))

        CLAIMS -> listOfNotNull(topic.claims()?.let(GuestStep::Claimed))

        BATTLE -> listOf(GuestStep.Battle(topic.body))

        NEW_CODE -> {
            newCode = true
            emptyList()
        }

        else -> emptyList() // This app knows no other.
    }

    private fun later(stage: Stage.CatchingUp, topic: Topic): List<GuestStep> {
        // The goodbye that follows it may come before this device has caught up.
        if (topic.name == NEW_CODE) return told(topic)
        if (topic.name in setOf(ADDRESSES, CLAIMS, BATTLE)) stage.topics[topic.name] = topic
        return emptyList()
    }

    /** The players of [seats] play on this device. */
    fun claim(seats: Set<SeatId>): List<GuestStep> =
        if (stage == Stage.Following) listOf(GuestStep.Send(claimsTopic(seats))) else emptyList()

    /** Says [said] about the battle to the host. It has to be one that [battleFits]. */
    fun battle(said: String): List<GuestStep> =
        if (stage == Stage.Following) listOf(GuestStep.Send(Topic(BATTLE, said))) else emptyList()

    private fun welcomed(welcome: Welcome, copy: Copy?): List<GuestStep> {
        val start = copy?.takeIf { it.game == welcome.game && !welcome.apart }?.lines ?: 0
        val sound = welcome.lines in maxOf(start, 1)..MOST_LINES && welcome.reign.sound
        if (!sound) return over(Parting.Unreadable)
        val next = Stage.CatchingUp(welcome, start)
        stage = next
        return if (start == welcome.lines) caughtUp(next) else emptyList()
    }

    private fun catchUp(stage: Stage.CatchingUp, message: Lines): List<GuestStep> {
        val arrived = stage.arrived
        val sound = message.follows(stage.start + arrived.size)
        arrived += message.lines
        stage.characters += message.characters()
        val count = stage.start + arrived.size
        val most = if (stage.offered == 0) stage.welcome.lines else MOST_LINES
        return when {
            !sound || count > most || stage.characters > MOST_CHARACTERS -> over(Parting.Unreadable)
            count < stage.welcome.lines -> emptyList()
            else -> caughtUp(stage)
        }
    }

    /**
     * All the host has is here. Where this device's file goes on from there, the host is to have the rest first, or the
     * game would jump back for everybody: what comes of that arrives as lines, with whatever else is saved meanwhile.
     */
    private fun caughtUp(stage: Stage.CatchingUp): List<GuestStep> {
        val game = stage.welcome.game
        val mine = saved(game)
        val theirs = stage.theirs(mine) ?: return over(Parting.Unreadable)
        val ahead = mine.size > theirs.size && mine.take(theirs.size) == theirs
        return when {
            !ahead -> join(stage)

            // The first of several messages.
            theirs.size < stage.offered -> emptyList()

            shares(game) && sendable(mine) -> {
                stage.offered = mine.size
                mine.inMessages(theirs.size) { from, lines -> GuestStep.Send(Rest(from, lines, mine.size)) }
            }

            else -> join(stage)
        }
    }

    /** The host's lines. Null when the file, [mine], has lost some that it had. */
    private fun Stage.CatchingUp.theirs(mine: List<String>) =
        if (mine.size < start) null else mine.take(start) + arrived

    /** Only now against the file: it may have grown since the hello, or the hello did not know which game it would be. */
    private fun join(stage: Stage.CatchingUp): List<GuestStep> {
        val game = stage.welcome.game
        val mine = saved(game)
        val whole = stage.theirs(mine) ?: return over(Parting.Unreadable)
        val apart = whole.take(mine.size) != mine
        this.stage = Stage.Following
        lines = whole.size
        characters = whole.sumOf { it.length.toLong() }
        lastOfOthers = lines
        val missing = if (apart) whole else whole.drop(mine.size)
        val welcome = stage.welcome
        val joined = GuestStep.Joined(game, mine.size, missing, welcome.reign, apart, battles = BATTLE in welcome.can)
        return listOf(joined) + stage.topics.values.flatMap(::told)
    }

    private fun added(message: Lines): List<GuestStep> {
        if (!message.follows(lines)) return over(Parting.Unreadable)
        lines += message.lines.size
        characters += message.characters()
        if (lines > MOST_LINES || characters > MOST_CHARACTERS) return over(Parting.Unreadable)
        othersBefore = lastOfOthers
        lastOfOthers = lines
        return listOf(GuestStep.Add(message.lines))
    }

    private fun Lines.characters() = lines.sumOf { it.length.toLong() }

    /** Whether these are lines, and the ones after the first [count]. */
    private fun Lines.follows(count: Int) = from == count && lines.areLines()

    fun act(command: Command): List<GuestStep> {
        val state = game() ?: return emptyList()
        val events = state.command()
        return if (events.isEmpty()) emptyList() else tap(Tap.Act(lines, command, events, advise(state, events)))
    }

    fun undo(acts: Int): List<GuestStep> = tap(Tap.Step(lines, TakeBack(acts)))

    fun redo(): List<GuestStep> = tap(Tap.Step(lines, BringBack))

    private fun tap(tap: Tap): List<GuestStep> = when {
        stage != Stage.Following -> emptyList()

        waiting.size >= MOST_TAPS -> listOf(GuestStep.Dropped(Refusal.NotSaved))

        else -> {
            waiting += tap
            proposeNext()
        }
    }

    /** One at a time: the next tap is for the game as the one before it leaves it. */
    private fun proposeNext(): List<GuestStep> {
        val steps = mutableListOf<GuestStep>()
        while (out == null) {
            val tap = waiting.removeFirstOrNull() ?: break
            steps += propose(tap)
        }
        return steps
    }

    private fun propose(tap: Tap): List<GuestStep> {
        val wish = when (tap) {
            is Tap.Step -> tap.wish.takeIf { tap.seen == lines }
            is Tap.Act -> again(tap)?.ifEmpty { return nothingLeft(tap) }?.let(::Do)
        } ?: return listOf(if (lastOfOthers > tap.seen) GuestStep.Dropped(Refusal.Stale) else GuestStep.TooSoon)
        val proposal = Propose(nextId++, lines, wish)
        if (proposal.encode().size > MAX_PROPOSAL) return listOf(GuestStep.Dropped(Refusal.NotSaved))
        out = Out(proposal, tap)
        return listOf(GuestStep.Send(proposal))
    }

    /** Behind this device's own tap, which did it already: a double End turn is not worth a word. */
    private fun nothingLeft(tap: Tap.Act) = if (tap.events.stepTimes()) listOf(GuestStep.TooSoon) else emptyList()

    /** What the tap makes of the game as it is now; null when that is not what was meant. */
    private fun again(tap: Tap.Act): List<GameEvent>? {
        if (tap.seen == lines) return tap.events
        val state = game() ?: return null
        val events = tap.command(state)
        val advice = advise(state, events)
        // Behind this device's own taps alone, one that nothing spoke against counts as it would on a single device.
        // Behind another's, or accepted against advice, it has to be what it was.
        val own = lastOfOthers <= tap.seen && tap.advice.isEmpty()
        return events.takeIf { advice == tap.advice && (own || events.meanTheSameAs(tap.events)) }
    }

    private fun answered(answer: Answer): List<GuestStep> {
        val asked = out?.takeIf { it.proposal.id == answer.id }
        val since = lines - (asked?.proposal?.base ?: lines)
        val sound = when (answer.refusal) {
            null -> since == 1
            Refusal.Stale -> since > 0
            Refusal.NotSaved, Refusal.Unreadable -> true
        }
        if (asked == null || !sound) return over(Parting.Unreadable)
        out = null
        return when (val refusal = answer.refusal) {
            null -> {
                // The line right before the answer was this device's own.
                lastOfOthers = othersBefore
                proposeNext()
            }

            Refusal.Stale -> propose(asked.tap) + proposeNext()

            else -> {
                waiting.clear()
                listOf(GuestStep.Dropped(refusal))
            }
        }
    }

    private fun timed(time: Time, now: Long): List<GuestStep> {
        val trip = now - time.sent
        if (trip !in 0..SLOWEST_ANSWER || time.host !in 0..LAST_TIME) return emptyList()
        val offset = time.host - (time.sent + trip / 2)
        // Then what was heard before says nothing of the clocks as they are now.
        val best = answers.minByOrNull { it.first }
        if (best != null && abs(offset - best.second) > (trip + best.first) / 2 + CLOCK_SLACK) answers.clear()
        answers += trip to offset
        if (answers.size > ANSWERS_KEPT) answers.removeFirst()
        return listOf(GuestStep.Shift(answers.minBy { it.first }.second))
    }

    private fun over(why: Parting, protocol: Int = PROTOCOL): List<GuestStep> {
        stage = Stage.Over
        return listOf(GuestStep.Over(why, protocol, newCode && why == Parting.Closed))
    }
}
