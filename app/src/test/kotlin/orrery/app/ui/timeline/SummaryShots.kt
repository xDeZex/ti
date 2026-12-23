package orrery.app.ui.timeline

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

/** A finished game opens the timeline on its summary. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SummaryShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("summary-phone", seats = 6)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("summary-tablet", seats = 6)

    @Test
    @Config(qualifiers = PHONE)
    fun `eight seats on phone`() = shoot("summary-crowded-phone", seats = 8)

    private fun shoot(name: String, seats: Int) {
        val app = Device().start(summaryGame(seats), Screen.Timeline)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}
