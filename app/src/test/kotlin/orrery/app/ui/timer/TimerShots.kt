package orrery.app.ui.timer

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
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("timer-phone", timed())

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("timer-tablet", timed())

    @Test
    @Config(qualifiers = PHONE)
    fun off() = shoot("timer-off-phone", game(seats = 3))

    private fun shoot(name: String, play: Script) {
        val app = Device().start(play, Screen.Timer)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
