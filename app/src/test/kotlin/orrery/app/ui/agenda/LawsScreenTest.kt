package orrery.app.ui.agenda

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertGrouped
import orrery.app.assertOneBrass
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.resolve

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LawsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: Script) {
        val app = Device().start(play, Screen.Laws)
        compose.setContent { Shell(app) }
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    @Test
    fun `without laws it says so`() {
        show(game(seats = 3))
        sees("No laws are in play.")
    }

    @Test
    fun `a law is listed with who was elected, removed and brought back by undo`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test law", AgendaType.Law, AgendaOutcome.ElectPlayer)
                resolve(Choice.Player(BEN))
            },
        )
        sees("Test law")
        sees("Ben")
        sees("Passed in round 1")

        compose.assertGrouped()
        compose.assertOneBrass()
        // A tap on the name removes nothing.
        compose.onNodeWithText("Test law").performClick()
        sees("Test law")

        compose.onNodeWithContentDescription("More: Test law").performScrollTo().performClick()
        compose.onNodeWithText("Remove").performClick()
        sees("No laws are in play.")

        compose.onNodeWithText("Undo:", substring = true).performClick()
        sees("Test law")
    }
}
