package orrery.app.ui.setup

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.ui.design.OrreryTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("setup-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("setup-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun notSaved() {
        val catalog = Device().start().catalog
        compose.setContent {
            OrreryTheme {
                SetupScreen(catalog, emptyList(), onStart = { "The game was not saved: no space left." }, onBack = {})
            }
        }
        compose.onNodeWithText("Start").performClick()
        compose.shoot("setup-not-saved-phone")
    }

    private fun shoot(name: String) {
        val app = Device().start()
        app.navigator.open(Screen.Setup)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Colour of player 1: Red").performClick()
        compose.shoot(name)
    }
}
