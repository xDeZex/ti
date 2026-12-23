package orrery.app.ui.timeline

import orrery.app.SessionState
import orrery.catalog.ObjectiveId
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.setTimer
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

/** Three rounds that [BEN] wins, with a turn every few minutes. */
fun summaryGame(seats: Int = 6, timer: TimerRules? = null): Script = game(seats = seats) {
    timer?.let { act { setTimer(it) } }
    reveal(ObjectiveId("corner"))
    score(BEN, ObjectiveId("corner"))
    addPoints(BEN, "custodians")
    repeat(3) { round ->
        repeat(seats) { turn ->
            now += (turn + 1) * 40_000L
            endTurn()
        }
        points(BEN, 2)
        points(ANNA, 2)
        points(CLEO, 1)
        points(SeatId(seats - 1), round)
        everyonePasses()
        if (round < 2) {
            nextRound()
            startActionPhase()
        }
    }
    endGame(BEN)
}

/** The open game as the session would hold it; the script's own times are kept. */
fun Script.session() = SessionState(GameId("summary"), log, state, CATALOG, undo = null, redo = null)
