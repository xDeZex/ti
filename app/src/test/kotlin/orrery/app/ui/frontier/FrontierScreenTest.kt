package orrery.app.ui.frontier

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.random.Random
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
import orrery.app.assertGrouped
import orrery.app.assertOneBrass
import orrery.app.ui.design.OrreryTheme
import orrery.catalog.ExpeditionSliceId
import orrery.catalog.GalacticEventId
import orrery.game.SeatId
import orrery.game.frontier.FractureRoll
import orrery.game.frontier.claimant
import orrery.game.frontier.giveStyx
import orrery.game.frontier.isFractureOpen
import orrery.game.frontier.setFractureOpen
import orrery.game.log.Act
import orrery.game.log.plus
import orrery.game.log.setEliminated
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.claim
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FrontierScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private lateinit var app: AppState

    private fun show(play: Script) {
        app = device.start(play, Screen.Frontier)
        compose.setContent { Shell(app) }
    }

    private fun tap(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    private fun row(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun menu(item: String, act: String) {
        tap("More: $item")
        compose.onNodeWithText(act).performClick()
    }

    private fun sees(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    private fun claimant(slice: String, of: AppState = app): SeatId? = compose.runOnIdle {
        checkNotNull(of.session.state.value).game.claimant(ExpeditionSliceId(slice))
    }

    @Test
    fun `two taps claim a slice, undo frees it, and a new process still has it`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        sees("0 of 6 slices claimed")

        row("Trade goods")
        tap("Ben claims Trade goods")
        assertEquals(BEN, claimant("trade_goods"))
        sees("1 of 6 slices claimed")

        compose.onNodeWithText("Undo: Ben claimed the Trade goods slice, Ben gained a breakthrough").performClick()
        assertEquals(null, claimant("trade_goods"))
        compose.onNodeWithText("Redo: Ben claimed the Trade goods slice, Ben gained a breakthrough").performClick()
        assertEquals(BEN, claimant("trade_goods", of = device.start()))
    }

    @Test
    fun `a claimed slice changes hands only after the advice`() {
        show(game(seats = 3, ruleset = EDGE_GAME) { claim(ANNA, "resources") })

        row("Resources")
        tap("Ben claims Resources")
        sees("Anna has already claimed the Resources slice.")
        assertEquals(ANNA, claimant("resources"))

        compose.onNodeWithText("Anyway").performClick()
        assertEquals(BEN, claimant("resources"))
    }

    @Test
    fun `a second slice in one turn is advised against`() {
        show(game(seats = 3, ruleset = EDGE_GAME) { claim(ANNA, "resources") })

        row("Influence")
        tap("Anna claims Influence")
        sees("Anna has already claimed a slice this turn.")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(null, claimant("influence"))
    }

    @Test
    fun `a slice row opens the choice of seat, and back or the row closes it`() {
        show(game(seats = 3, ruleset = EDGE_GAME) { claim(ANNA, "resources") })
        compose.onNode(hasText("Resources") and hasText("Anna")).assertExists()
        compose.onNode(hasText("Influence") and hasText("Free")).assertExists()

        row("Influence")
        compose.onNodeWithContentDescription("Ben claims Influence").assertExists()
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Ben claims Influence").assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Frontier, app.navigator.current) }

        row("Influence")
        row("Influence")
        compose.onNodeWithContentDescription("Ben claims Influence").assertDoesNotExist()
    }

    @Test
    fun `claiming a slice from Now is four taps`() {
        app = device.start(game(seats = 3, ruleset = EDGE_GAME))
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Tools").performClick()
        row("Expedition")
        row("Resources")
        tap("Ben claims Resources")
        assertEquals(BEN, claimant("resources"))
    }

    @Test
    fun `a roll that is due stands in the dock, and back or the cross leaves the real die`() {
        show(game(seats = 3, ruleset = EDGE_GAME) { breakthrough(BEN) })
        compose.onNodeWithText("Roll").assertIsDisplayed()
        compose.assertOneBrass()
        compose.assertGrouped()

        compose.onNodeWithText("Real die").performClick()
        compose.onNodeWithContentDescription("The die shows 10").assertIsDisplayed()
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Roll").assertIsDisplayed()

        compose.onNodeWithText("Real die").performClick()
        compose.onNodeWithContentDescription("Cancel").performClick()
        compose.onNodeWithText("Roll").assertIsDisplayed()
    }

    @Test
    fun `without the box there is no board`() {
        show(game(seats = 3))
        sees("This game is played without Thunder's Edge.")
        compose.onNodeWithText("Resources").assertDoesNotExist()
    }

    private fun open() = compose.runOnIdle { checkNotNull(app.session.state.value).game.isFractureOpen() }

    @Test
    fun `a first claim asks for the roll, and a real die is typed`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        compose.onNodeWithText("Roll").assertDoesNotExist()
        row("Resources")
        tap("Ben claims Resources")
        sees("Ben rolls for the Fracture")
        sees("It opens on 1 or 10.")

        compose.onNodeWithText("Real die").performClick()
        compose.onNodeWithContentDescription("The die shows 10").performClick()
        compose.onNodeWithText("OK").assertIsDisplayed().performClick()
        compose.onNodeWithText("OK").assertDoesNotExist()
        assertEquals(true, open())
    }

    @Test
    fun `the app's die is thrown once and its value kept`() {
        var state by mutableStateOf(game(seats = 3, ruleset = EDGE_GAME) { breakthrough(BEN) }.state)
        val expected = (1..10).random(Random(1))
        compose.setContent {
            OrreryTheme {
                FrontierScreen(
                    state,
                    onAct = { command ->
                        // Like the advice gate and the session: asked for twice, done once.
                        state.command()
                        state += Act(0, state.command())
                    },
                    Random(1),
                )
            }
        }
        compose.onNodeWithText("Roll").performClick()
        compose.runOnIdle { assertEquals(FractureRoll(BEN, expected), state.frontier.lastRoll) }
    }

    @Test
    fun `a breakthrough is set by hand, and the roll can be let go`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        tap("Gain Cleo's breakthrough")
        sees("Cleo rolls for the Fracture")
        compose.onNodeWithText("No roll").performClick()
        compose.onNodeWithText("Roll").assertDoesNotExist()
        assertEquals(false, open())
        menu("Cleo's breakthrough", "Remove")
        compose.onNodeWithContentDescription("Gain Cleo's breakthrough").assertExists()
    }

    @Test
    fun `the Fracture is opened and closed by hand`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        row("Open Fracture")
        assertEquals(true, open())
        row("Close Fracture")
        assertEquals(false, open())
    }

    @Test
    fun `Styx changes hands with one tap, and only once the Fracture is open`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        compose.onNodeWithText("Styx").assertDoesNotExist()
        row("Open Fracture")
        compose.assertOneBrass()
        compose.assertGrouped()

        tap("Styx goes to Anna")
        assertEquals(1, points(ANNA))
        tap("Styx goes to Ben")
        assertEquals(listOf(0, 1), listOf(points(ANNA), points(BEN)))
        menu("Styx", "Lose point")
        assertEquals(0, points(BEN))
    }

    private fun points(seat: SeatId) = compose.runOnIdle { checkNotNull(app.session.state.value).game.points(seat) }

    @Test
    fun `the chosen galactic events are shown with their gist, and the others are not`() {
        val event = CATALOG.galacticEvents.single { it.id == GalacticEventId("total_war") }
        show(game(seats = 3, ruleset = EDGE_GAME.copy(galacticEvents = setOf(event.id))))
        compose.onNodeWithText(event.name).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(event.summary).performScrollTo().assertIsDisplayed()
        CATALOG.galacticEvents.filter { it != event }.forEach { compose.onNodeWithText(it.name).assertDoesNotExist() }
    }

    @Test
    fun `without a galactic event there is no word of them`() {
        show(game(seats = 3, ruleset = EDGE_GAME))
        compose.onNodeWithText("Galactic events").assertDoesNotExist()
    }

    @Test
    fun `an eliminated seat keeps what it has and can be given nothing`() {
        show(
            game(seats = 3, ruleset = EDGE_GAME) {
                claim(BEN, "resources")
                act { setFractureOpen(true) }
                act { giveStyx(BEN) }
                act { setEliminated(BEN, true) }
            },
        )
        // On its slice, its breakthrough and Styx.
        compose.onAllNodesWithText("Eliminated", substring = true).assertCountEquals(3)
        compose.onNodeWithContentDescription("More: Ben's breakthrough").assertExists()
        compose.onNodeWithContentDescription("Gain Ben's breakthrough").assertDoesNotExist()
        compose.onNodeWithContentDescription("Gain Anna's breakthrough").assertExists()
        compose.onNodeWithContentDescription("Styx goes to Anna").assertExists()

        row("Influence")
        compose.onNodeWithContentDescription("Anna claims Influence").assertExists()
        compose.onNodeWithContentDescription("Ben claims Influence").assertDoesNotExist()

        tap("Styx goes to Anna")
        compose.onNodeWithContentDescription("Styx goes to Ben").assertDoesNotExist()
        menu("Ben's breakthrough", "Remove")
        compose.onNodeWithContentDescription("Gain Ben's breakthrough").assertDoesNotExist()
    }
}
