package orrery.testkit

import orrery.catalog.Catalog
import orrery.catalog.ObjectiveId
import orrery.catalog.RulesetConfig
import orrery.catalog.VpSourceId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.advise
import orrery.game.log.fold
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.answerSecondary
import orrery.game.round.closeSecondaries
import orrery.game.round.endTurn
import orrery.game.round.finishStatus
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.round.pick
import orrery.game.round.play
import orrery.game.round.startActionPhase
import orrery.game.score.addPoints
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.losePoint
import orrery.game.score.reopenGame
import orrery.game.score.reveal
import orrery.game.score.setSecretCount
import orrery.game.score.toggleScore
import orrery.game.score.transferPoint
import orrery.game.score.unreveal
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats

val ANNA = SeatId(0)
val BEN = SeatId(1)
val CLEO = SeatId(2)
val DAN = SeatId(3)
val EVE = SeatId(4)
val FINN = SeatId(5)
val GRETA = SeatId(6)
val HUGO = SeatId(7)

private val names = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn", "Greta", "Hugo")

val BASE_GAME = RulesetConfig(pok = false, thundersEdge = false, vpTarget = 10, galacticEvents = emptySet())

/** Parsed once per test run. */
val CATALOG: Catalog by lazy { Catalog.load() }

/**
 * Plays a game through the commands the screens use:
 * `game(seats = 6) { endTurn(); points(BEN, 1); undo() }.state`. A package adds its own commands as extensions
 * that call [Script.act].
 *
 * Without strategy cards the turns go clockwise from the [speaker], which is all most tests need, so a script is in the
 * action phase at once; [startIn] the strategy phase to pick cards.
 */
fun game(
    seats: Int = 6,
    ruleset: RulesetConfig = BASE_GAME,
    speaker: SeatId = ANNA,
    startIn: Phase = Phase.Action,
    play: Script.() -> Unit = {},
): Script {
    val players = defaultSeats(seats).map { it.copy(name = names[it.id.index]) }
    val skip = if (startIn == Phase.Strategy) emptyList() else listOf(PhaseEntered(Phase.Action))
    return Script(createGame(players, ruleset, speaker) + skip).apply(play)
}

class Script(first: List<GameEvent>) {
    /** The time of the next record; every record moves it on by a second. */
    var now = 1_000_000L

    var log = GameLog()
        private set

    val state: GameState get() = fold(CATALOG, log)

    init {
        act { first }
    }

    /** One tap; like in the app, one that does nothing leaves no act. */
    fun act(command: Command) {
        val events = state.command()
        if (events.isNotEmpty()) record(Act(now, events))
    }

    /** The advice codes [command] would draw now; its events are not applied. */
    fun advice(command: Command): List<String> = state.let { advise(it, it.command()) }.map { it.code }

    /** One record for as many acts as can be withdrawn, none when that is nothing. */
    fun undo(acts: Int = 1) {
        val count = minOf(acts, log.liveActs.size - 1)
        if (count > 0) record(Undo(now, count))
    }

    /** What the Undo button does. */
    fun tapUndo() = record(log.undo(now))

    fun redo() = record(Redo(now))

    /** What the Redo button does. */
    fun tapRedo() = record(log.redo(now))

    /** The cards of these initiative numbers go to the seats whose pick it is, in turn. */
    fun pick(vararg initiatives: Int) = initiatives.forEach { initiative ->
        act { pick(setup.ruleset.strategyCards().first { it.initiative == initiative }.id) }
    }

    fun startActionPhase() = act { startActionPhase() }

    /** The active seat plays the card of this [initiative] number. */
    fun play(initiative: Int) = act { play(setup.ruleset.strategyCards().first { it.initiative == initiative }.id) }

    fun follow(seat: SeatId) = act { answerSecondary(seat, used = true) }

    fun skip(seat: SeatId) = act { answerSecondary(seat, used = false) }

    fun everyonesDone() = act { closeSecondaries() }

    fun finishStatus() = act { finishStatus() }

    fun endTurn() = act { endTurn() }

    fun pass() = act { pass() }

    /** Everyone still in the round passes, which leads to the status phase. */
    fun everyonePasses() {
        while (state.activeSeat() != null) pass()
    }

    fun nextRound() = act { nextRound() }

    fun points(seat: SeatId, change: Int) = act { adjustPoints(seat, change) }

    fun reveal(objective: ObjectiveId) = act { reveal(objective) }

    fun score(seat: SeatId, objective: ObjectiveId) = act { toggleScore(seat, objective) }

    fun unreveal(objective: ObjectiveId) = act { unreveal(objective) }

    fun secrets(seat: SeatId, count: Int) = act { setSecretCount(seat, count) }

    /** [source] is an id of the catalog's `vp-sources.json`. */
    fun addPoints(seat: SeatId, source: String, sign: Int = 1) = act { addPoints(seat, VpSourceId(source), sign) }

    fun transfer(grant: GrantId, to: SeatId) = act { transferPoint(grant, to) }

    fun lose(grant: GrantId) = act { losePoint(grant) }

    fun endGame(seat: SeatId) = act { endGame(seat) }

    fun reopen() = act { reopenGame() }

    private fun record(record: Record) {
        log += record
        now += 1_000
    }
}
