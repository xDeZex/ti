package orrery.app.ui.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Claims
import orrery.app.LARGEST_TEXT
import orrery.app.LONG_NAMES
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.SMALL_PHONE
import orrery.app.SMALL_PHONE_SIDEWAYS
import orrery.app.assertInReach
import orrery.app.assertReads
import orrery.app.longNamed
import orrery.app.ui.design.MORE_BELOW
import orrery.app.ui.design.OrreryTheme
import orrery.game.SeatId

/** Eight long names, two of them taken on another device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedSeatsTest {
    @get:Rule
    val compose = createComposeRule()

    private val seats = longNamed().state.setup.seats
    private val elsewhere = setOf(SeatId(0), SeatId(6))

    private fun prompt() = compose.setContent {
        OrreryTheme {
            Box(Modifier.fillMaxSize())
            SeatsPrompt(seats, elsewhere, onAnswer = {})
        }
    }

    private fun assertEachInReach() = LONG_NAMES.forEach {
        compose.onNode(hasText(it) and isSelectable()).performScrollTo().assertInReach()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun promptLargestText() {
        prompt()
        compose.assertReads("claim-prompt-largest-text")
        assertEachInReach()
    }

    /** Where not all eight are in sight, something says that there are more. */
    private fun sideways(name: String) {
        prompt()
        compose.assertReads(name)
        compose.onNodeWithTag(MORE_BELOW, useUnmergedTree = true).assertIsDisplayed()
        assertEachInReach()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun promptSideways() = sideways("claim-prompt-sideways")

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun promptSidewaysSmall() = sideways("claim-prompt-sideways-small")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun devicesLargestText() {
        compose.setContent {
            OrreryTheme { SeatsHere(seats, Claims(setOf(SeatId(1)), elsewhere), {}, Modifier, null) }
        }
        compose.assertReads("claim-devices-largest-text")
    }
}
