package orrery.app.ui.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.PlayerColor
import orrery.game.setup.defaultSeats

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ColorPickerTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the chosen colour is written, to hold against the plastic`() {
        val seat = defaultSeats(3).first().copy(color = PlayerColor.Purple)
        compose.setContent { OrreryTheme { Window { NameAndColor(seat, {}) {} } } }

        compose.onNodeWithText("Colour: Purple").assertIsDisplayed()
    }
}
