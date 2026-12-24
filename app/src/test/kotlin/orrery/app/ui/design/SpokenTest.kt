package orrery.app.ui.design

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

/** What TalkBack is told, which no picture shows. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SpokenTest {
    @get:Rule
    val compose = createComposeRule()

    private val seats = game(seats = 3).state.setup.seats

    private val theirTurn = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, THEIR_TURN)
    private val noSelection = SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected)

    @Test
    fun `only the row whose turn it is says so, and none says it is not selected`() {
        compose.setContent {
            OrreryTheme {
                Window {
                    Section(null) {
                        SeatRow(seats[BEN.index], SeatState.Active, onClick = {})
                        SeatRow(seats[CLEO.index], SeatState.Waiting, onClick = {})
                    }
                }
            }
        }

        compose.onNodeWithText("Ben").assert(theirTurn).assert(noSelection)
        compose.onNodeWithText("Cleo").assert(noSelection)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun `an active row that only informs is one stop with the turn`() {
        compose.setContent { OrreryTheme { Window { SeatRow(seats[BEN.index], SeatState.Active) } } }

        compose.onNodeWithText("Ben").assert(theirTurn)
    }

    @Test
    fun `a row that is marked for something else does not say that it has the turn`() {
        compose.setContent {
            OrreryTheme { Window { SeatRow(seats[BEN.index], SeatState.Active, activeSays = "Has yet to answer") } }
        }

        compose.onNodeWithText("Ben")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Has yet to answer"))
    }

    @Test
    fun `a row says the player's colour`() {
        compose.setContent { OrreryTheme { Window { SeatRow(seats[BEN.index], SeatState.Waiting, onClick = {}) } } }

        compose.onNode(hasText("Ben")).assert(hasContentDescription("${seats[BEN.index].color.name} pieces"))
    }

    @Test
    fun `a problem is announced`() {
        compose.setContent { OrreryTheme { Window { Problem("Nothing was done") } } }

        compose.onNodeWithText("Nothing was done")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
