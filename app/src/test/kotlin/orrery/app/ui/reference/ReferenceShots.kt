package orrery.app.ui.reference

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferenceShots {
    @get:Rule
    val compose = createComposeRule()

    private fun show() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Reference").performClick()
    }

    private fun open() {
        compose.onNode(hasSetTextAction()).performTextInput("leadership")
        compose.onNodeWithText("Leadership").performClick()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneList() {
        show()
        compose.shoot("reference-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneEntry() {
        show()
        open()
        compose.shoot("reference-entry-phone")
    }

    private fun openFaction() {
        compose.onNode(hasSetTextAction()).performTextInput("sard")
        compose.onNodeWithText("Sardakk Norr").performClick()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneFaction() {
        show()
        openFaction()
        compose.shoot("reference-faction-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletFaction() {
        show()
        openFaction()
        compose.shoot("reference-faction-tablet")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() {
        show()
        open()
        compose.shoot("reference-tablet")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneInGame() {
        val app = Device().start(game(seats = 3) {}, Screen.Reference)
        compose.setContent { Shell(app) }
        compose.shoot("reference-in-game-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletInGame() {
        val app = Device().start(game(seats = 3) {}, Screen.Reference)
        compose.setContent { Shell(app) }
        open()
        compose.shoot("reference-in-game-tablet")
    }
}
