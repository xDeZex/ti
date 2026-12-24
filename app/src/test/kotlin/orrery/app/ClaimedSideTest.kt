package orrery.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.event.ActiveSeatSet
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN

private fun hasStateDescription(start: String, substring: Boolean) = SemanticsMatcher("state starts with $start") {
    it.config.getOrNull(SemanticsProperties.StateDescription)?.startsWith(start) == substring
}

/** A device that one player has to themselves starts from their side. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ClaimedSideTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    private fun claimedByBen() = FakeSharing(claims = Claims(mine = setOf(BEN)))

    @Test
    fun `on a player's own device the other side of the active player is theirs`() {
        val play = gameOfFactions()
        play.act { listOf(PhaseEntered(Phase.Action), ActiveSeatSet(ANNA)) }
        val app = device.start(play, Screen.Combat)
        val sharing = claimedByBen()
        compose.setContent { Shell(app, sharing = sharing) }
        compose.onNode(hasContentDescription("Attacker faction") and hasStateDescription("Anna", substring = true))
            .assertExists()
        compose.onNode(hasContentDescription("Defender faction") and hasStateDescription("Ben", substring = true))
            .assertExists()
    }

    @Test
    fun `a card is played by the side whose player has this device`() {
        val app = device.startShared(AnnaOnBen.rolledUntil { true }, Screen.Fight)
        val sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN)))
        compose.setContent { Shell(app, sharing = sharing) }

        compose.tapAsShown("Play a card")

        compose.onNode(hasText("Ben", substring = true) and isSelectable() and hasAnyAncestor(isDialog()))
            .assertIsSelected()
    }
}
