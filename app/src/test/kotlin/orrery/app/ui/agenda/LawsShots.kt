package orrery.app.ui.agenda

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.agendaCards
import orrery.game.agenda.openAgenda
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LawsShots {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, theme: Theme? = null, correct: Boolean = false) {
        val play = game(seats = 6) {
            agendaPhase()
            act { openAgenda(agendaCards("Minister of War").first()) }
            resolve(Choice.Player(BEN))
            openAgenda("House rule", AgendaType.Law, AgendaOutcome.ForAgainst)
            resolve(Choice.For)
            openCard("regulations")
            resolve(Choice.Against)
        }
        val app = Device().start(play, Screen.Laws)
        theme?.let(app::chooseTheme)
        compose.setContent { Shell(app) }
        if (correct) {
            compose.onNodeWithText("Fleet Regulations").performClick()
            compose.shoot(name, compose.onNode(isDialog()))
        } else {
            compose.shoot(name)
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("laws-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun correctPhone() = shoot("laws-correct-phone", correct = true)

    @Test
    @Config(qualifiers = PHONE)
    fun directivePhone() {
        val play = game(seats = 4) {
            agendaPhase()
            openCard("execution")
            rider(CLEO, Choice.Player(ANNA), imperial = true)
            resolve(Choice.Player(BEN))
        }
        val app = Device().start(play, Screen.Laws)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Public Execution").performClick()
        compose.shoot("laws-directive-phone", compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("laws-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun dayPhone() = shoot("laws-day-phone", Theme.Day)

    @Test
    @Config(qualifiers = TABLET)
    fun dayTablet() = shoot("laws-day-tablet", Theme.Day)
}
