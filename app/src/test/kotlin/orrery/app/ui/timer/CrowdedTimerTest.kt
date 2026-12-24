package orrery.app.ui.timer

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.LARGEST_TEXT
import orrery.app.LONG_NAMES
import orrery.app.PHONE
import orrery.app.SMALL_PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertReads
import orrery.app.longNamed
import orrery.game.clock.TimerRules

/** The timer strip and the banks with eight long names. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedTimerTest {
    @get:Rule
    val compose = createComposeRule()

    private fun banks(name: String) {
        val app = Device().start(longNamed(), Screen.Timer, TimerRules.Default)
        compose.setContent { Shell(app) }
        compose.assertReads(name)
        compose.onNodeWithText(LONG_NAMES.last()).performScrollTo()
        compose.assertReads("$name-last")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun smallPhone() = banks("timer-small")

    @Test
    @Config(qualifiers = PHONE, fontScale = LARGEST_TEXT)
    fun largestText() = banks("timer-largest-text")

    @Test
    @Config(qualifiers = TABLET, fontScale = LARGEST_TEXT)
    fun tabletLargestText() = banks("timer-tablet-largest-text")
}
