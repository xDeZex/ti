package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.now.NowScreen
import orrery.game.log.Advice
import orrery.testkit.game

/** The sheet over Now. Nothing advises yet, so the advice is made up and Now is framed here as Nav does it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdviceGateShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("advice-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("advice-tablet")

    private fun shoot(name: String) {
        val app = Device().start(game(seats = 6) { endTurn() }, Screen.Now)
        val session = app.session.state.value!!
        compose.setContent {
            OrreryTheme {
                AdviceGate(
                    app.session,
                    Screen.Now,
                    advice = { _, _, _ -> listOf(Advice("test", "Ben has not played their strategy card yet.")) },
                ) { act ->
                    GameFrame(session, Screen.Now, {}, {}, {}) { NowScreen(session.game, act, agenda = {}) }
                }
            }
        }
        compose.onNodeWithText("Pass").performClick()
        compose.shoot(name)
    }
}
