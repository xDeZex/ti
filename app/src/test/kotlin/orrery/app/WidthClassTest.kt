package orrery.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.openAgenda
import orrery.game.agenda.resolveAgenda
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

/** A tablet that is turned goes from two panes to one and back: what was open or typed stays. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = TABLET)
class WidthClassTest {
    @get:Rule
    val compose = createComposeRule()

    private var wide by mutableStateOf(true)

    private fun show(play: Script, screen: Screen.InGame = Screen.Now) {
        val app = Device().start(play, screen)
        compose.setContent {
            Box(Modifier.requiredSize(if (wide) 1280.dp else 800.dp, 800.dp)) { Shell(app) }
        }
    }

    private fun turn() {
        wide = false
        compose.waitForIdle()
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun type(label: String, text: String) = field(label).performTextInput(text)

    private fun typed(label: String, text: String) = field(label).assertTextContains(text)

    @Test
    fun `the agenda search stays`() {
        show(game(seats = 6) { agendaPhase() })
        type("Card or name", "zzz")
        turn()
        typed("Card or name", "zzz")
    }

    @Test
    fun `a rider half filled in stays open`() {
        show(
            game(seats = 6) {
                agendaPhase()
                openAgenda()
            },
        )
        compose.onNodeWithText("Rider or prediction").performClick()
        compose.onNodeWithText("Choose the predicted outcome").assertDoesNotExist()
        compose.onNode(hasText("Cleo") and hasClickAction()).performClick()
        turn()
        compose.onNodeWithText("Choose the predicted outcome").assertIsDisplayed()
    }

    @Test
    fun `the sheet to add a technology stays open`() {
        show(game(seats = 6), Screen.Players)
        compose.onNodeWithContentDescription("Add technology to Anna").performClick()
        type("Technology name", "zzz")
        turn()
        typed("Technology name", "zzz")
    }
}

/** What was typed into an agenda is still there after a look at a tool. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LookAwayTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the agenda search stays over a look at the players`() {
        val app = Device().start(game(seats = 6) { agendaPhase() }, Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        compose.onNode(hasSetTextAction()).assertTextContains("zzz")

        compose.runOnIdle { app.navigator.switchTo(Screen.Players) }
        compose.runOnIdle { app.navigator.switchTo(Screen.Now) }

        compose.onNode(hasSetTextAction()).assertTextContains("zzz")

        // The second tap takes Score back to its top, and nothing else.
        repeat(2) { compose.onNode(hasText("Score") and isSelectable()).performClick() }
        compose.onNode(hasText("Now") and isSelectable()).performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("zzz")
    }

    @Test
    fun `a search for one agenda is not there for the next`() {
        val app = Device().start(game(seats = 3) { agendaPhase() }, Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        compose.onNode(hasSetTextAction()).assertTextContains("zzz")

        compose.runOnIdle { app.navigator.switchTo(Screen.Players) }
        // As when another device records them.
        compose.runOnIdle {
            app.session.perform { openAgenda("", AgendaType.Directive, AgendaOutcome.ForAgainst) }
            app.session.perform { resolveAgenda(Choice.Against) }
        }
        compose.runOnIdle { app.navigator.switchTo(Screen.Now) }

        compose.onNodeWithText("Second agenda").assertExists()
        compose.onNodeWithText("zzz").assertDoesNotExist()
    }
}

/** A vote that was being made up is still there after a look at a seat's planets. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LookAwayVoteTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a vote half entered stays over a look at the players`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda()
            },
            Screen.Now,
        )
        compose.setContent { Shell(app) }
        compose.onNode(hasText("For") and isSelectable()).performClick()

        compose.runOnIdle { app.navigator.switchTo(Screen.Players) }
        compose.runOnIdle { app.navigator.switchTo(Screen.Now) }

        compose.onNodeWithText("Choose an outcome").assertDoesNotExist()
    }

    @Test
    fun `a name half entered is shown as long as it can be cast`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda(outcome = AgendaOutcome.ElectPlanet)
            },
            Screen.Now,
        )
        compose.setContent { Shell(app) }
        compose.onNode(hasSetTextAction()).performTextInput("zzz")

        compose.runOnIdle { app.navigator.switchTo(Screen.Players) }
        compose.runOnIdle { app.navigator.switchTo(Screen.Now) }

        compose.onNode(hasSetTextAction()).assertTextContains("zzz")
    }
}
