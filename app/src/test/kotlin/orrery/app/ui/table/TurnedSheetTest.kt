package orrery.app.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.scoredSecrets
import orrery.game.score.secretObjectives
import orrery.game.score.unrevealed
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

/** A sheet is a window of its own, and still faces the player its panel faces. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TurnedSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private var app by mutableStateOf<AppState?>(null)

    @Test
    fun `on a phone the sheet to reveal from faces as the panel does`() = revealSheetFacesThePanel()

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the sheet to reveal from faces as the panel does`() = revealSheetFacesThePanel()

    @Test
    fun `on a phone the sheet of secrets faces as the panel does`() = secretSheetFacesThePanel()

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the sheet of secrets faces as the panel does`() = secretSheetFacesThePanel()

    @Test
    fun `on a phone the agenda's sheets and the advice above them face as the panel does`() = agendaSheetsFaceThePanel()

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the agenda's sheets and the advice above them face as the panel does`() =
        agendaSheetsFaceThePanel()

    private fun revealSheetFacesThePanel() {
        show()
        for ((look, faced) in LOOKS) {
            start(look, revealing = true)
            val card = game().unrevealed().sortedWith(compareBy({ it.stage }, { it.name })).first()
            val opener = compose.onNodeWithText("Reveal objective")
            assertEquals(faced, opener.quarterTurns())

            opener.performClick()
            assertSheetFaces("Reveal an objective", faced)
            compose.onNodeWithContentDescription("Close").assertInReach().performClick()
            inSheet("Reveal an objective").assertDoesNotExist()

            opener.performClick()
            tapBeside()
            inSheet("Reveal an objective").assertDoesNotExist()

            opener.performClick()
            compose.onNodeWithText("${card.name} · stage ${card.stage}").assertInReach().performClick()
            inSheet("Reveal an objective").assertDoesNotExist()
            assertContains(game().score.revealed, card.id)
        }
    }

    private fun secretSheetFacesThePanel() {
        show()
        for ((look, faced) in LOOKS) {
            start(look, revealing = false)
            val card = game().secretObjectives().sortedWith(compareBy({ it.stage }, { it.name })).first()
            val opener = compose.onNodeWithContentDescription("Anna: secret objective")
            assertEquals(faced, opener.quarterTurns())

            // It may have to be scrolled to, which a turned column does not do for a test.
            opener.performSemanticsAction(SemanticsActions.OnClick)
            assertSheetFaces("Anna's secrets", faced)
            compose.onNodeWithContentDescription("Close").assertInReach().performClick()
            inSheet("Anna's secrets").assertDoesNotExist()

            opener.performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText(card.name).assertInReach().performClick()
            inSheet("Anna's secrets").assertDoesNotExist()
            assertContains(game().scoredSecrets(ANNA), card)
        }
    }

    private fun agendaSheetsFaceThePanel() {
        show()
        for ((look, _) in LOOKS) {
            start(look) {
                agendaPhase()
                openAgenda("Test motion")
            }
            // The panel faces the voter, who is another once the rider bars Ben.
            var faced = compose.onNodeWithText("Rider or prediction").quarterTurns()
            press("Rider or prediction")
            assertSheetFaces("Rider or prediction", faced)
            pressInSheet("Ben")
            pressInSheet("For")
            pressInSheet("Add")
            inSheet("Rider or prediction").assertDoesNotExist()

            faced = compose.onNodeWithText("Ben votes anyway").quarterTurns()
            press("Ben votes anyway")
            assertSheetFaces("Ben votes anyway", faced)
            pressInSheet("For")
            pressInSheet("4")
            pressInSheet("Cast")
            assertSheetFaces("Anyway", faced)
            inSheet("Anyway").assertInReach().performClick()
            inSheet("Ben votes anyway").assertDoesNotExist()
            assertEquals(listOf(BEN), game().agenda.open?.votes?.map { it.seat })
        }
    }

    // These may have to be scrolled to, which a turned column does not do for a test.
    private fun press(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun pressInSheet(text: String) = inSheet(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun show() = compose.setContent { app?.let { Shell(it) } }

    /** A new game in the status phase, at the step to score or, when [revealing], the one after it. */
    private fun start(look: TableLook, revealing: Boolean) = start(look) {
        everyonePasses()
        if (revealing) act { finishStep(StatusStep.ScoreObjectives) }
    }

    private fun start(look: TableLook, script: Script.() -> Unit) {
        app = Device().start(game(seats = 3, play = script), Screen.Table).also { it.chooseTable(look) }
        compose.waitForIdle()
    }

    private fun game() = app!!.session.state.value!!.game

    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun assertSheetFaces(title: String, faced: Int) {
        assertEquals(faced, inSheet(title).quarterTurns())
    }

    /** In the margin round the sheet, on the scrim. */
    private fun tapBeside() {
        compose.onNode(isDialog()).performTouchInput { click(topLeft + Offset(1f, 1f)) }
    }

    private companion object {
        /**
         * How the table view is left, and how far that turns the panel to Anna, the speaker. Standing, it turns
         * nothing.
         */
        val LOOKS = listOf(
            TableLook(flat = true) to 2,
            TableLook(flat = true, shift = 2) to 3,
            TableLook(flat = false, turn = 1) to 0,
        )
    }
}
