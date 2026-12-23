package orrery.app.ui.score

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScoreShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("score-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("score-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `eight long names on phone`() {
        val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
        val app = Device().start(Script(createGame(seats, BASE_GAME)), Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot("score-crowded-phone")
    }

    private fun shoot(name: String) {
        val play = game(seats = 6) {
            endTurn()
            pass()
            endTurn()
            points(ANNA, 3)
            points(BEN, 5)
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
