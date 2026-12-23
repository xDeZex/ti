package orrery.app.ui.now

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.log.setEliminated
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("now-phone", turns)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("now-tablet", turns)

    @Test
    @Config(qualifiers = TABLET)
    fun sixTablet() = shoot("now-six-tablet", six)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun sidewaysPhone() = shoot("now-sideways-phone", turns)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun crowdedSidewaysPhone() = shoot("now-crowded-sideways-phone", crowded())

    @Test
    @Config(qualifiers = PHONE)
    fun eliminatedPhone() = shoot("now-eliminated-phone", withoutOne())

    @Test
    @Config(qualifiers = TABLET)
    fun eliminatedTablet() = shoot("now-eliminated-tablet", withoutOne())

    private fun withoutOne() = game(seats = 4) { act { setEliminated(BEN, true) } }

    @Test
    @Config(qualifiers = PHONE)
    fun strategyPhone() = shoot("strategy-phone", picking)

    @Test
    @Config(qualifiers = TABLET)
    fun strategyTablet() = shoot("strategy-tablet", picking)

    @Test
    @Config(qualifiers = PHONE)
    fun turnOrderPhone() = shoot("turn-order-phone", picked)

    @Test
    @Config(qualifiers = TABLET)
    fun turnOrderTablet() = shoot("turn-order-tablet", picked)

    /** The second round of a game of six, two cards with trade goods on them. */
    private val picking = game(seats = 6, speaker = BEN, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        everyonePasses()
        nextRound()
        pick(7, 2)
    }

    private val picked = game(seats = 3, startIn = Phase.Strategy) { pick(8, 4, 2, 1, 5, 3) }

    @Test
    @Config(qualifiers = PHONE)
    fun secondariesPhone() = shoot("secondaries-phone", politics)

    @Test
    @Config(qualifiers = TABLET)
    fun secondariesTablet() = shoot("secondaries-tablet", politics)

    /** Four players with two cards each; one has passed. */
    private val turns = game(seats = 4, startIn = Phase.Strategy) {
        pick(1, 6, 3, 4, 8, 5, 7, 2)
        startActionPhase()
        play(1)
        everyonesDone()
        endTurn()
        pass()
        points(ANNA, 3)
        points(BEN, 5)
    }

    private val six = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        play(1)
        everyonesDone()
        endTurn()
        endTurn()
    }

    private val politics = game(seats = 6, startIn = Phase.Strategy) {
        pick(3, 4, 5, 6, 7, 8)
        startActionPhase()
        play(3)
        follow(BEN)
        skip(CLEO)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun statusPhone() = shoot("status-phone", status)

    @Test
    @Config(qualifiers = TABLET)
    fun statusTablet() = shoot("status-tablet", status)

    @Test
    @Config(qualifiers = PHONE)
    fun crowdedPhone() = shoot("now-crowded-phone", crowded())

    @Test
    @Config(qualifiers = TABLET)
    fun crowdedTablet() = shoot("now-crowded-tablet", crowded())

    @Test
    @Config(qualifiers = PHONE)
    fun crowdedSecondariesPhone() = shoot("secondaries-crowded-phone", crowded { play(5) })

    /** The scoring is still to do, so its order shows. */
    private val status = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        repeat(6) { pass() }
        listOf(StatusStep.RevealObjective, StatusStep.DrawActionCards).forEach { step -> act { finishStep(step) } }
    }

    /** Eight seats with long names, the active one's among them. */
    private fun crowded(play: Script.() -> Unit = {}): Script {
        val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
        return Script(createGame(seats, BASE_GAME)).apply {
            pick(5, 6, 7, 8, 1, 2, 3, 4)
            startActionPhase()
            repeat(4) { pass() }
            play()
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun overPhone() = shoot("over-phone", over)

    @Test
    @Config(qualifiers = TABLET)
    fun overTablet() = shoot("over-tablet", over)

    private val over = game(seats = 6) {
        points(BEN, 10)
        endGame(BEN)
    }

    private fun shoot(name: String, play: Script) {
        val app = Device().start(play, Screen.Now)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
