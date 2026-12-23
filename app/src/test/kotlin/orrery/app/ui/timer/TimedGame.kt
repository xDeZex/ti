package orrery.app.ui.timer

import orrery.game.clock.TimerRules
import orrery.game.clock.setTimer
import orrery.game.round.Phase
import orrery.testkit.Script
import orrery.testkit.game

/** A turn with the timer on: Anna's, unless [play] says otherwise. */
internal fun timed(rules: TimerRules = TimerRules.Default, play: Script.() -> Unit = {}): Script = game(seats = 3) {
    act { setTimer(rules) }
    play()
}

/** A strategy card has just been played, and the table follows it. */
internal fun following(): Script = game(seats = 3, startIn = Phase.Strategy) {
    act { setTimer(TimerRules.Default) }
    pick(1, 2, 3, 4, 5, 6)
    startActionPhase()
    play(1)
}
