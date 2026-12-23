package orrery.app.ui.about

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.update.UpdateState
import orrery.app.update.release

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AboutShots {
    @get:Rule
    val compose = createComposeRule()

    private val offer = UpdateState.Available(release(57, notes = "Faster start\nClearer strategy cards"))
    private val failure = UpdateState.Failed("The download failed: no connection to GitHub.", release(57))

    @Test
    @Config(qualifiers = PHONE)
    fun `idle on phone`() = shoot(UpdateState.Idle, "about-idle-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun `offer on phone`() = shoot(offer, "about-update-available-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `offer on tablet`() = shoot(offer, "about-update-available-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `failure on phone`() = shoot(failure, "about-update-failed-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun `ready on phone`() = shoot(UpdateState.ReadyToInstall(release(57)), "about-update-ready-phone")

    private fun shoot(update: UpdateState, name: String) {
        val app = Device().start()
        compose.setContent { Shell(app, update) }
        compose.onNodeWithText("About").performClick()
        compose.shoot(name)
    }
}
