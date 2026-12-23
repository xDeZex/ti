package orrery.app.ui.timeline

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Window
import orrery.game.round.Phase
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CorrectionsShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shootTop(played(), "corrections-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shootTop(played(), "corrections-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `eight long names on phone`() = shootTopAndEnd(crowded(), "corrections-crowded-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `eight long names on tablet`() = shootTopAndEnd(crowded(), "corrections-crowded-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `strategy cards on phone`() = shootCards("corrections-cards-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `strategy cards on tablet`() = shootCards("corrections-cards-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `turn and passing on phone`() = shootForm("Turn and passing", "corrections-turns-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `turn and passing on tablet`() = shootForm("Turn and passing", "corrections-turns-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `back in after the last pass on phone`() {
        show(game(seats = 6) { everyonePasses() })
        open("Turn and passing")
        compose.onNodeWithContentDescription("Finn back in").performScrollTo()
        compose.shoot("corrections-back-in-phone")
    }

    private fun open(form: String) = compose.onNodeWithText(form).performScrollTo().performClick()

    private fun shootForm(form: String, name: String) {
        show(played())
        open(form)
        compose.shoot(name)
    }

    private fun shootCards(name: String) {
        show(
            game(seats = 6, startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 8)
                startActionPhase()
                endTurn()
            },
        )
        open("Strategy cards")
        compose.onNodeWithContentDescription("Card Trade").performScrollTo().performClick()
        compose.onNodeWithText("Put Trade back").performScrollTo()
        compose.shoot(name)
    }

    private fun played() = game(seats = 6) {
        endTurn()
        pass()
    }

    private fun crowded(): Script {
        val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
        return Script(createGame(seats, BASE_GAME))
    }

    private fun show(play: Script) {
        val state = play.state
        compose.setContent {
            StillTheme { Window { ScrollingPane { Corrections(state) {} } } }
        }
    }

    private fun shootTop(play: Script, name: String) {
        show(play)
        compose.shoot(name)
    }

    private fun shootTopAndEnd(play: Script, name: String) {
        show(play)
        open("Points")
        compose.shoot(name)
        compose.onNodeWithContentDescription("Close").performScrollTo().performClick()
        open("Counters")
        compose.onNodeWithContentDescription("Strategy plus 1").performScrollTo()
        compose.shoot("$name-end")
    }
}
