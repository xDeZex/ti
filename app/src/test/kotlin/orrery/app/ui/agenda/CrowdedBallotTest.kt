package orrery.app.ui.agenda

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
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
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.SMALL_PHONE
import orrery.app.SMALL_PHONE_SIDEWAYS
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.TABLET_UPRIGHT
import orrery.app.assertInReach
import orrery.app.assertReads
import orrery.app.assertWhole
import orrery.app.cover
import orrery.app.longNamed
import orrery.app.pinned
import orrery.game.agenda.Choice
import orrery.testkit.agendaPhase
import orrery.testkit.openCard
import orrery.testkit.vote

/** The election of a player among eight with long names, six of the votes cast, so the longest tally there is. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedBallotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View

    private fun show(votes: Int = 6) {
        val app = Device().start(
            longNamed {
                agendaPhase()
                openCard("minister_war")
                repeat(votes) { vote(Choice.Player(state.setup.seats[it].id), 14) }
            },
        )
        compose.setContent {
            view = LocalView.current
            Shell(app)
        }
    }

    private fun candidate(name: String): SemanticsNodeInteraction = compose.onNode(hasText(name) and isSelectable())

    private fun key(text: String) =
        if (text == "Delete") compose.onNode(hasContentDescription(text)) else compose.pinned(text)

    private fun assertKeysInReach() = (listOf("Clear", "Delete") + (0..9).map { "$it" }).forEach {
        key(it).assertInReach()
    }

    private fun assertActsInReach() = listOf("Abstain", "Cast").forEach { compose.pinned(it).assertInReach() }

    private fun assertEveryCandidateReads() = LONG_NAMES.forEach {
        candidate(it).performScrollTo().assertInReach()
    }

    /** A phone on its side: who votes, a candidate and the pad at once; with the largest text a candidate scrolls up. */
    private fun sideways(name: String, seen: Boolean = true) {
        show()
        compose.assertReads(name)
        if (seen) candidate(LONG_NAMES[0]).assertWhole()
        assertActsInReach()
        assertKeysInReach()
        assertEveryCandidateReads()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun smallPhoneSideways() = sideways("ballot-sideways-small")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun phoneSideways() = sideways("ballot-sideways")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET, fontScale = LARGEST_TEXT)
    fun phoneSidewaysLargestText() = sideways("ballot-sideways-largest-text", seen = false)

    private fun upright(name: String) {
        show()
        compose.assertReads(name)
        assertActsInReach()
        assertEveryCandidateReads()
        compose.pinned(LONG_NAMES[0]).performScrollTo().performClick()
        compose.assertReads("$name-chosen")
        assertKeysInReach()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun smallPhone() = upright("ballot-small")

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = LARGEST_TEXT)
    fun smallPhoneLargestText() = upright("ballot-small-largest-text")

    private fun tablet(name: String) {
        show()
        // The bars of a 10" tablet.
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        compose.assertReads(name)
        LONG_NAMES.forEach { candidate(it).assertInReach() }
        assertActsInReach()
        assertKeysInReach()
        LONG_NAMES.take(6).forEach { compose.onNode(hasText("$it 14")).assertWhole() }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletLandscape() = tablet("ballot-tablet")

    @Test
    @Config(qualifiers = TABLET_UPRIGHT)
    fun tabletUpright() = tablet("ballot-tablet-upright")

    @Test
    @Config(qualifiers = TABLET, fontScale = LARGEST_TEXT)
    fun tabletLargestText() = upright("ballot-tablet-largest-text")

    @Test
    @Config(qualifiers = TABLET_UPRIGHT, fontScale = LARGEST_TEXT)
    fun tabletUprightLargestText() = upright("ballot-tablet-upright-largest-text")
}
