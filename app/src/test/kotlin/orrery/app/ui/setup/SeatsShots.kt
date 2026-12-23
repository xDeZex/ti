package orrery.app.ui.setup

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import orrery.app.openSeat
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.game.setup.setFaction
import orrery.testkit.ANNA
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SeatsShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("tablet")

    private fun shoot(device: String) {
        val play = game(seats = 6) { act { setFaction(ANNA, FactionId("sol")) } }
        val app = Device().start(play, Screen.Seats)
        compose.setContent { Shell(app) }
        compose.shoot("seats-$device")
        compose.openSeat(1, "Anna")
        compose.shoot("seats-open-seat-$device")
        compose.onNodeWithContentDescription("Setup checklist of player 1").performScrollTo().performClick()
        compose.shoot("seats-checklist-$device", compose.onNode(isDialog()))
    }
}
