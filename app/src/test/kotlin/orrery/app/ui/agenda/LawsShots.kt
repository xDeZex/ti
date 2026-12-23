package orrery.app.ui.agenda

import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import orrery.testkit.BEN
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.resolve

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LawsShots {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, theme: Theme? = null) {
        val play = game(seats = 6) {
            agendaPhase()
            act { openAgenda(agendaCards("Minister of War").first()) }
            resolve(Choice.Player(BEN))
            openAgenda("House rule", AgendaType.Law, AgendaOutcome.ForAgainst)
            resolve(Choice.For)
        }
        val app = Device().start(play, Screen.Laws)
        theme?.let(app::chooseTheme)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("laws-phone")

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
