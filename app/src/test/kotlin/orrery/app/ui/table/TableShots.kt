package orrery.app.ui.table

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
import orrery.store.Theme
import orrery.testkit.game

/** With a problem to show, the worst case for the room: a game that can only be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TableShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("table-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("table-tablet")

    @Test
    @Config(qualifiers = TABLET)
    fun day() = shoot("table-day-tablet", Theme.Day)

    private fun shoot(name: String, theme: Theme = Theme.Night) {
        val device = Device()
        device.start(game(seats = 6) { endTurn() }, Screen.Table).chooseTheme(theme)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
