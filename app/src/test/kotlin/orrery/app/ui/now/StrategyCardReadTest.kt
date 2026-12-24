package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.Window
import orrery.game.log.Command
import orrery.game.round.Phase
import orrery.testkit.game

/** Holding a strategy card asks what it does, and never takes it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StrategyCardReadTest {
    @get:Rule
    val compose = createComposeRule()

    private val acts = mutableListOf<Command>()
    private val play = game(seats = 3, startIn = Phase.Strategy) { pick(1) }

    private fun show() = compose.setContent {
        OrreryTheme {
            Window { NowScreen(play.state, { acts += it }, agenda = { Text("agenda slot") }) }
        }
    }

    private fun card(name: String) = play.state.setup.ruleset.strategyCards().single { it.name == name }

    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun tile(name: String) = compose.onNodeWithContentDescription(name, substring = true)

    @Test
    fun `holding a card shows what it does and picks nothing`() {
        show()
        tile("4 Construction").performTouchInput { longClick() }

        val card = card("Construction")
        (card.primary + card.secondary).forEach { inSheet(it).assertExists() }
        assertEquals(emptyList(), acts)

        compose.onNodeWithContentDescription("Close").performClick()
        inSheet(card.primary.first()).assertDoesNotExist()
        tile("4 Construction").performClick()
        assertEquals(1, acts.size)
    }

    @Test
    fun `a card that is taken can still be read`() {
        show()
        tile("1 Leadership").assertIsNotEnabled().performTouchInput { longClick() }

        inSheet(card("Leadership").primary.first()).assertIsDisplayed()
        assertEquals(emptyList(), acts)
    }

    @Test
    fun `talkback is told what holding a card does`() {
        show()
        val reads = SemanticsMatcher("long click reads the card") {
            it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Read the card"
        }
        tile("4 Construction").assert(reads)
        tile("1 Leadership").assert(reads)
    }
}
