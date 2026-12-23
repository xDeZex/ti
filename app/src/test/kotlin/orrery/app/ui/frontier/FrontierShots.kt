package orrery.app.ui.frontier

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
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.claim
import orrery.testkit.game
import orrery.testkit.rollFracture
import orrery.testkit.styx

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrontierShots {
    @get:Rule
    val compose = createComposeRule()

    private val play = game(seats = 6, ruleset = EDGE_GAME) {
        claim(ANNA, "resources")
        rollFracture(4)
        endTurn()
        claim(BEN, "trade_goods")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("frontier-phone", play)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("frontier-tablet", play)

    @Test
    @Config(qualifiers = PHONE)
    fun `the rest on phone`() = shootRest("frontier-rest-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `the rest on tablet`() = shootRest("frontier-rest-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `eight long names on phone`() {
        val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
        shoot("frontier-crowded-phone", Script(createGame(seats, EDGE_GAME)).apply { claim(BEN, "resources") })
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `by day on phone`() = shoot("frontier-day-phone", play, Theme.Day)

    @Test
    @Config(qualifiers = TABLET)
    fun `by day on tablet`() = shoot("frontier-day-tablet", play, Theme.Day)

    /** With one slice asking who claims it. */
    private fun shoot(name: String, play: Script, theme: Theme? = null) {
        val app = Device().start(play, Screen.Frontier)
        theme?.let(app::chooseTheme)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Influence").performClick()
        compose.shoot(name)
    }

    /** Scrolled to the end, with factions chosen. */
    private fun shootRest(name: String) {
        val factions = listOf("argent", "crimson", "arborec", null)
        val seats = defaultSeats(4).map { it.copy(faction = factions[it.id.index]?.let(::FactionId)) }
        val play = Script(createGame(seats, EDGE_GAME)).apply {
            claim(ANNA, "resources")
            rollFracture(10)
            styx(BEN)
        }
        val app = Device().start(play, Screen.Frontier)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("More: Styx").performScrollTo()
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `events on phone`() = shootEvents("frontier-events-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `events on tablet`() = shootEvents("frontier-events-tablet")

    private fun shootEvents(name: String) {
        val events = listOf("mobilization", "civilized_society", "total_war").map(::GalacticEventId).toSet()
        val app = Device().start(game(seats = 6, ruleset = EDGE_GAME.copy(galacticEvents = events)), Screen.Frontier)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Total War").performScrollTo()
        compose.shoot(name)
    }
}
