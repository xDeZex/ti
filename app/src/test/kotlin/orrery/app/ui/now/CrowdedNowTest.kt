package orrery.app.ui.now

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.LARGEST_TEXT
import orrery.app.LONG_NAMES
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.SMALL_PHONE
import orrery.app.SMALL_PHONE_SIDEWAYS
import orrery.app.Shell
import orrery.app.assertInReach
import orrery.app.assertReads
import orrery.app.assertWhole
import orrery.app.longNamed
import orrery.testkit.Script

/** The phases of Now with eight long names, where height is short. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedNowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script) {
        val app = Device().start(play)
        compose.setContent { Shell(app) }
    }

    private fun picking() = longNamed()

    private fun following() = longNamed {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
        play(1)
    }

    private fun card(name: String): SemanticsNodeInteraction = compose.onNode(hasContentDescription(name))

    /** A row of cards to take stands whole on arrival. */
    private fun strategy(name: String) {
        show(picking())
        compose.assertReads(name)
        card("1 Leadership").assertInReach()
        card("2 Diplomacy").assertInReach()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun strategySidewaysSmall() = strategy("strategy-sideways-small")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun strategySideways() = strategy("strategy-sideways")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun strategyLargestText() {
        strategy("strategy-largest-text")
        card("3 Politics").assertInReach()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun strategySmall() {
        strategy("strategy-small")
        card("3 Politics").assertInReach()
    }

    /** The first follower's row stands whole on arrival, with both answers. */
    private fun secondaries(name: String) {
        show(following())
        compose.assertReads(name)
        listOf("Done", "Skip").forEach {
            compose.onNodeWithContentDescription("${LONG_NAMES[1]}: $it").assertInReach()
        }
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun secondariesSidewaysSmall() = secondaries("secondaries-sideways-small")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun secondariesSideways() = secondaries("secondaries-sideways")

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun secondariesSmall() = secondaries("secondaries-small")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun secondariesLargestText() {
        show(following())
        compose.assertReads("secondaries-largest-text")
    }

    private fun turnOrder(name: String, whole: Int) {
        show(longNamed { pick(1, 2, 3, 4, 5, 6, 7, 8) })
        compose.assertReads(name)
        LONG_NAMES.take(whole).forEach { compose.onNode(hasText(it)).assertWhole() }
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun turnOrderSidewaysSmall() = turnOrder("order-sideways-small", whole = 1)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun turnOrderSmall() = turnOrder("order-small", whole = 2)
}
