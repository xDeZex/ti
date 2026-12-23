package orrery.app.ui.tools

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
import orrery.testkit.ANNA
import orrery.testkit.EDGE_GAME
import orrery.testkit.claim
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolsShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("tools-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("tools-tablet")

    /** With the expedition and a slice claimed, so that every row is there. */
    private fun shoot(name: String) {
        val play = game(seats = 6, ruleset = EDGE_GAME) { claim(ANNA, "resources") }
        val app = Device().start(play, Screen.Tools)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
