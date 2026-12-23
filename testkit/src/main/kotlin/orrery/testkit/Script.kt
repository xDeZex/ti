package orrery.testkit

import orrery.catalog.Catalog
import orrery.catalog.RulesetConfig
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.fold
import orrery.game.round.endTurn
import orrery.game.round.nextRound
import orrery.game.round.pass
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.reopenGame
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
 */
fun game(
    seats: Int = 6,
    ruleset: RulesetConfig = BASE_GAME,
    speaker: SeatId = ANNA,
    play: Script.() -> Unit = {},
): Script {
    val players = defaultSeats(seats).map { it.copy(name = names[it.id.index]) }
    return Script(createGame(players, ruleset, speaker)).apply(play)
}

class Script(first: List<GameEvent>) {
    /** The time of the next record; every record moves it on by a second. */
    var now = 1_000_000L

    var log = GameLog()
        private set

    val state: GameState get() = fold(CATALOG, log.liveActs)

    init {
        act { first }
    }

    /** One tap; like in the app, one that does nothing leaves no act. */
    fun act(command: Command) {
        val events = state.command()
        if (events.isNotEmpty()) record(Act(now, events))
    }

    /** Like the session: one record for as many acts as can be withdrawn, none when that is nothing. */
    fun undo(acts: Int = 1) {
        val count = minOf(acts, log.liveActs.size - 1)
        if (count > 0) record(Undo(now, count))
    }

    fun redo() = record(Redo(now))

    fun endTurn() = act { endTurn() }

    fun pass() = act { pass() }

    fun nextRound() = act { nextRound() }

    fun points(seat: SeatId, change: Int) = act { adjustPoints(seat, change) }

    fun endGame(seat: SeatId) = act { endGame(seat) }

    fun reopen() = act { reopenGame() }

    private fun record(record: Record) {
        log += record
        now += 1_000
    }
}
