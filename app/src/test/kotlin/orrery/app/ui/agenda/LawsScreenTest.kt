package orrery.app.ui.agenda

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
import orrery.app.assertScreenRules
import orrery.app.sees
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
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

    @Test
    fun `without laws it says so`() {
        show(game(seats = 3))
        compose.sees("No laws are in play.")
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
        compose.sees("Test law")
        compose.sees("Ben")
        compose.sees("Passed in round 1")

        compose.assertScreenRules()
        // A tap on the name removes nothing.
        compose.onNodeWithText("Test law").performClick()
        compose.sees("Test law")

        compose.onNodeWithContentDescription("More: Test law").performScrollTo().performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.sees("No laws are in play.")

        compose.onNodeWithText("Undo:", substring = true).performClick()
        compose.sees("Test law")
    }

    @Test
    fun `removing a law that takes a point with it says whose`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openCard("censure")
                resolve(Choice.Player(BEN))
            },
        )
        compose.onNodeWithContentDescription("More: Political Censure").performScrollTo().performClick()
        compose.onNodeWithText("Remove: Ben loses 1 VP").performClick()
        compose.sees("No laws are in play.")
    }
}
