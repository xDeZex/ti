package orrery.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.catalog.ObjectiveId
import orrery.game.agenda.abstain
import orrery.game.agenda.onTable
import orrery.game.agenda.voter
import orrery.game.clock.seatTime
import orrery.game.round.Phase
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NavTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    /** The process is killed, and the app started again. */
    private fun restart() {
        compose.waitForIdle()
        app = device.start()
        compose.waitForIdle()
    }

    private fun show() = compose.setContent { key(app) { Shell(app) } }

    private fun typeName(name: String) {
        compose.openSeat(1)
        compose.onNodeWithContentDescription("Name of player 1").performScrollTo().performTextReplacement(name)
    }

    private fun seesName(name: String) = compose.onNodeWithText(name).assertExists()

    @Test
    fun `what was entered in setup is there after leaving it and after a restart`() {
        show()
        compose.tap("New game")
        typeName("Ada")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.tap("New game")
        seesName("Ada")

        compose.onNodeWithContentDescription("Back").performClick()
        restart()
        compose.tap("New game")
        seesName("Ada")

        // Killed while setup is on the screen.
        restart()
        seesName("Ada")
    }

    @Test
    fun `starting the game clears the setup draft`() {
        show()
        compose.tap("New game")
        typeName("Ada")
        compose.onNodeWithText("Start").performClick()
        compose.runOnUiThread { app.navigator.home() }
        compose.tap("New game")
        compose.onNodeWithText("Ada").assertDoesNotExist()
    }

    @Test
    fun `setup can be started over, and that can be taken back`() {
        show()
        compose.tap("New game")
        compose.onNodeWithText("Start over").assertDoesNotExist()
        typeName("Ada")
        compose.fromMore("Start over")
        compose.onNodeWithText("Ada").assertDoesNotExist()
        compose.fromMore("Undo start over")
        seesName("Ada")

        compose.fromMore("Start over")
        restart()
        compose.onNodeWithText("Ada").assertDoesNotExist()
    }

    @Test
    fun `a setup draft that cannot be read gives a new one`() {
        device.fileSystem.createDirectories(FILES)
        listOf("{nonsense", """{"count":99}""", """{"seats":[]}""").forEach { damaged ->
            device.fileSystem.write(SETTINGS) {
                val quoted = damaged.replace("\"", "\\\"")
                writeUtf8("""{"setupDraft":"$quoted","theme":"day"}""")
            }
            assertEquals(Theme.Day, device.start().theme)
        }
        app = device.start()
        show()
        compose.tap("New game")
        compose.onNodeWithContentDescription("6 players").assertIsSelected()
    }

    @Test
    fun `a game that is over leads from Now to its summary, and back returns`() = summaryFromNow()

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does on a tablet`() = summaryFromNow()

    private fun summaryFromNow() {
        app = device.start(
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
            },
        )
        show()

        compose.onNodeWithText("Game summary").assertInReach().performClick()
        compose.onNodeWithText("Summary").assertIsSelected()
        compose.onNodeWithText("Share as image").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Game summary").assertIsDisplayed()
    }

    @Test
    fun `All games is in the menu of Now`() {
        app = device.start(game(seats = 3))
        show()
        compose.fromMore("All games")
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `a finished game's Now leads to All games`() {
        app = device.start(
            game(seats = 3) {
                points(BEN, 10)
                endGame(BEN)
            },
        )
        show()
        compose.tap("All games")
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `a game that is still running has no way to a summary on Now`() {
        app = device.start(game(seats = 3))
        show()
        compose.onNodeWithText("Game summary").assertDoesNotExist()
    }

    private fun sees(text: String) = compose.onAllNodesWithText(text).onFirst().assertIsDisplayed()

    @Test
    fun `round and phase stand on the four destinations and on every tool`() {
        app = device.start(
            game(seats = 3) {
                everyonePasses()
                finishStatus()
                startActionPhase()
            },
        )
        show()
        for (destination in listOf("Score", "Players", "Tools", "Now")) {
            compose.onNodeWithText(destination).performClick()
            compose.onNodeWithContentDescription("Round 2, Action phase").assertIsDisplayed()
        }
        val tools = listOf(
            Screen.Combat,
            Screen.Reference,
            Screen.Laws,
            Screen.Frontier,
            Screen.Timeline,
            Screen.Seats,
            Screen.Timer,
            Screen.Devices,
        )
        for (tool in tools) {
            compose.runOnIdle { app.navigator.open(tool) }
            sees("Round 2 · Action")
            compose.back()
        }
    }

    @Test
    fun `Join a game is opened from home, is there after a restart, and leads back home`() {
        show()
        compose.tap("Join a game")
        compose.onNodeWithContentDescription("Address").assertIsDisplayed()
        restart()
        compose.onNodeWithContentDescription("Address").assertIsDisplayed()

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `Several devices is in sight in Tools without scrolling`() = sharingInSight()

    @Test
    @Config(qualifiers = TABLET)
    fun `so it is on a tablet`() = sharingInSight()

    private fun sharingInSight() {
        app = device.start(game(seats = 3), Screen.Tools)
        show()
        compose.onNodeWithText("Several devices").assertInReach()
    }

    @Test
    fun `Several devices is opened from Tools, is there after a restart, and leads back to Tools`() {
        app = device.start(game(seats = 3), Screen.Tools)
        show()
        compose.tap("Several devices")
        compose.onNodeWithText("Share this game").assertIsDisplayed()
        restart()
        compose.onNodeWithText("Share this game").assertIsDisplayed()

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Tools, app.navigator.current) }
    }

    @Test
    fun `combat opened on Now leads back to Now, which stays marked`() {
        app = device.start(game(seats = 3))
        show()
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Combat").performClick()
        compose.onNodeWithText("Now").assertIsSelected()

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `combat opened on Tools leads back to Tools, which stays marked`() {
        app = device.start(game(seats = 3), Screen.Tools)
        show()
        compose.onNodeWithText("Combat").performScrollTo().performClick()
        compose.onNodeWithText("Tools").assertIsSelected()

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Tools, app.navigator.current) }
    }

    @Test
    fun `the timeline is reached from Now, which stays marked, and back returns`() {
        app = device.start(game(seats = 3))
        show()
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Timeline").performClick()
        compose.onNodeWithText("Correct").assertIsDisplayed()
        compose.onNodeWithText("Now").assertIsSelected()

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    private fun game() = app.session.state.value!!.game

    @Test
    fun `a meal with the app open is nobody's time, paused on Now`() {
        app = device.start(game(seats = 3))
        show()
        compose.fromMore("Pause")
        compose.onNodeWithText("Paused").assertIsDisplayed()
        val before = compose.runOnIdle { game().seatTime(ANNA, device.clock.time) }
        device.clock.time += 40 * 60_000
        compose.tapAsShown("End turn")
        compose.runOnIdle {
            assertEquals(before, game().seatTime(ANNA, device.clock.time))
            assertFalse(game().clock.paused)
        }
    }

    @Test
    fun `the other destinations have Pause and Resume in their bar`() {
        app = device.start(game(seats = 3), Screen.Score)
        show()
        listOf("Score", "Players", "Tools").forEach {
            compose.tapAsShown(it)
            compose.tapAsShown("Pause")
            compose.tapAsShown("Resume")
        }
        compose.runOnIdle { assertFalse(game().clock.paused) }
    }

    @Test
    fun `a game that is over has no Pause`() {
        app = device.start(game(seats = 3) { endGame(ANNA) }, Screen.Score)
        show()
        compose.onNodeWithText("Pause").assertDoesNotExist()
    }

    /** One cruiser on each side, from the sides that are on the screen. */
    private fun intoBattle() {
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
        compose.tapAsShown("Start the battle")
        compose.onNodeWithText("Battle").assertIsDisplayed()
    }

    @Test
    fun `a battle leads back to the sides and goes on from there, until it is done`() {
        show()
        compose.tap("Combat")
        intoBattle()
        compose.onNodeWithText("Attacker rolls 1 die").performClick()

        compose.back()
        compose.onNodeWithText("Continue the battle").performClick()
        compose.onNodeWithText("Defender rolls 1 die").assertIsDisplayed()

        compose.tapAsShown("Fast")
        compose.fightToTheEnd()
        compose.tapAsShown("Done")
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
        compose.onNodeWithText("Add units to both sides").assertIsDisplayed()
        compose.onNodeWithText("Bring back the last battle").assertIsDisplayed()
    }

    @Test
    fun `a battle that is over can be opened again until it is done, and another in its place is said`() {
        show()
        compose.tap("Combat")
        intoBattle()
        compose.tapAsShown("Fast")
        compose.fightToTheEnd()
        compose.back()
        restart()
        compose.onNodeWithText("Takes the place of the battle above").assertIsDisplayed()
        compose.onNodeWithText("See how it ended").performClick()
        compose.onNodeWithText("Done").assertIsDisplayed()

        compose.back()
        compose.tapAsShown("Start the battle")
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()
    }

    @Test
    fun `other fleets leave the battle where it was`() {
        show()
        compose.tap("Combat")
        intoBattle()
        compose.onNodeWithText("Attacker rolls 1 die").performClick()
        compose.back()
        compose.onNodeWithText("Start the battle").assertDoesNotExist()
        compose.tapDescribed("More: Defender Fighter")
        compose.onNodeWithText("Round 1 · with other fleets than here").assertIsDisplayed()
        compose.onNodeWithText("Takes the place of the battle above").assertIsDisplayed()
        compose.onNodeWithText("Continue the battle").performClick()
        compose.onNodeWithText("Defender rolls 1 die").assertIsDisplayed()
    }

    @Test
    fun `the way back to a battle says that space cannon are still to fire`() {
        show()
        compose.tap("Combat")
        compose.tapDescribed("More: Attacker PDS")
        intoBattle()
        compose.back()
        compose.onNodeWithText("Space cannon, before round 1").assertIsDisplayed()
    }

    private fun attack(who: String) {
        compose.tapDescribed("More: $who")
        compose.onNodeWithText("Start a battle").performClick()
    }

    private fun assertSide(side: String, player: String) = compose.onNodeWithContentDescription("$side faction")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$player, Any faction"))

    @Test
    fun `a battle started from a player's row has both sides set, and keeps what is entered for the two`() {
        app = device.start(game(seats = 3))
        show()

        attack("Cleo")
        compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
        assertSide("Attacker", "Anna")
        assertSide("Defender", "Cleo")
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")

        compose.back()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
        attack("Cleo")
        compose.onNodeWithText("Start the battle").assertExists()
    }

    @Test
    fun `a battle under way is still there after another is set up from a row`() {
        app = device.start(game(seats = 3))
        show()
        attack("Cleo")
        intoBattle()
        compose.onNodeWithText("Anna rolls 1 die").performClick()
        compose.back()
        compose.back()

        attack("Ben")
        assertSide("Defender", "Ben")
        compose.onNodeWithText("Continue the battle").performClick()
        compose.onNodeWithText("Cleo rolls 1 die").assertIsDisplayed()
    }

    @Test
    fun `a battle in a game stands over its sides, and says round and phase`() {
        app = device.start(game(seats = 3), Screen.Combat)
        show()
        intoBattle()
        compose.runOnIdle { assertEquals(Screen.Fight, app.navigator.current) }
        sees("Round 1 · Action")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
        compose.onNodeWithText("Continue the battle").assertIsDisplayed()
    }

    @Test
    fun `a killed battle is back on its screen, can be stepped back, and is still there from the odds`() {
        app = device.start(game(seats = 3), Screen.Combat)
        show()
        intoBattle()
        compose.onNodeWithText("Anna rolls 1 die").performClick()
        restart()
        compose.runOnIdle { assertEquals(Screen.Fight, app.navigator.current) }
        compose.onNodeWithText("Defender rolls 1 die").assertIsDisplayed()

        compose.onNodeWithText("Undo: Attacker rolled").performClick()
        restart()
        compose.onNodeWithText("Anna rolls 1 die").assertIsDisplayed()

        compose.back()
        restart()
        compose.onNodeWithText("Continue the battle").assertIsDisplayed()
    }

    @Test
    fun `a killed battle from home is back on its screen, and in no game`() {
        app = device.start(game(seats = 3))
        app.navigator.home()
        app.navigator.open(Screen.Battle)
        show()
        intoBattle()
        restart()
        compose.runOnIdle { assertEquals(Screen.Skirmish, app.navigator.current) }
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()

        compose.runOnUiThread {
            app.openGame(app.savedGames().single().id)
            app.navigator.open(Screen.Combat)
        }
        compose.onNodeWithText("Continue the battle").assertDoesNotExist()
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
        compose.onNodeWithText("Takes the place of a battle begun elsewhere").assertIsDisplayed()
        compose.runOnUiThread { app.navigator.open(Screen.Fight) }
        compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
    }

    @Test
    fun `a battle whose file is broken leads back to the odds`() {
        app = device.start(game(seats = 3), Screen.Combat)
        show()
        intoBattle()
        device.fileSystem.write(BATTLE) { writeUtf8("{nonsense") }
        restart()
        compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
    }

    @Test
    fun `a tap on the destination that is shown returns to its top`() {
        app = device.start(game(seats = 3), Screen.Players)
        show()
        compose.tap("Anna")
        compose.onNodeWithContentDescription("Back").assertExists()
        compose.onNodeWithText("Players").performClick()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test
    fun `a row of the turn order opens that seat's sheet`() {
        app = device.start(game(seats = 3))
        show()
        compose.tap("Cleo")
        compose.runOnIdle { assertEquals(Screen.Players, app.navigator.current) }
        compose.onNodeWithContentDescription("Back").assertExists()
        compose.onNodeWithText("Cleo").assertExists()
    }

    @Test
    fun `the agenda is a stop of the round once the custodians are taken, or in its phase`() {
        val three = listOf(Phase.Strategy, Phase.Action, Phase.Status)
        assertEquals(three, stagePhases(game(seats = 3).state))
        assertEquals(Phase.entries, stagePhases(game(seats = 3) { addPoints(BEN, "custodians") }.state))
        assertEquals(Phase.entries, stagePhases(game(seats = 3) { agendaPhase() }.state))
    }

    @Test
    fun `the back gesture and the back button both return home`() {
        val app = Device().start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Check for updates").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("New game").assertIsDisplayed()

        compose.onNodeWithText("About").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }

    private fun goBack() {
        compose.waitForIdle() // What the tap before it opened is there by then.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun `back ends the edit mode of the objectives before it leaves the screen`() {
        app = device.start(game(seats = 3) { reveal(ObjectiveId("corner")) }, Screen.Score)
        show()
        compose.tap("Edit")
        goBack()
        compose.onNodeWithText("Done").assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Score, app.navigator.current) }
        goBack()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `back closes the choice of who has the 0 token before it leaves the game`() {
        app = device.start(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 4, 8, 3, 5) })
        show()
        compose.tap("0 token: nobody")
        goBack()
        compose.onNodeWithText("0 token: nobody").assertExists()
        compose.onAllNodesWithText("Who has the 0 token?").assertCountEquals(0)
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `a look at the rules leaves a vote as far as it was entered`() {
        app = device.start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("First")
            },
        )
        show()
        compose.onNodeWithText("Choose an outcome").assertExists()
        compose.tap("For")
        compose.onNodeWithText("Choose an outcome").assertDoesNotExist()
        compose.runOnIdle { app.navigator.open(Screen.Reference) }
        compose.waitForIdle()
        goBack()
        compose.onNodeWithText("Cast").assertExists()
        compose.onNodeWithText("Choose an outcome").assertDoesNotExist()
    }

    @Test
    fun `a vote half entered is not the next voter's`() {
        app = device.start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("First")
            },
        )
        show()
        compose.tap("For")
        compose.runOnIdle {
            app.navigator.open(Screen.Reference)
            val game = app.session.state.value!!.game
            val voter = checkNotNull(game.voter())
            app.session.perform { abstain(voter, game.onTable()) }
        }
        compose.waitForIdle()
        goBack()
        compose.onNodeWithText("Choose an outcome").assertExists()
    }

    @Test
    fun `a look at the odds leaves the open sheet of a player open, and another destination closes it`() {
        app = device.start(game(seats = 3), Screen.Players)
        show()
        compose.tap("Anna")
        compose.runOnIdle { app.navigator.open(Screen.Laws) }
        compose.waitForIdle()
        goBack()
        compose.onNodeWithContentDescription("Back").assertExists()

        compose.onNodeWithText("Score").performClick()
        compose.onNodeWithText("Players").performClick()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test
    fun `a tool left with back opens afresh`() {
        app = device.start(game(seats = 3))
        show()
        compose.runOnIdle { app.navigator.open(Screen.Reference) }
        compose.onNodeWithText("Search").performTextInput("Meca")
        goBack()
        compose.runOnIdle { app.navigator.open(Screen.Reference) }
        compose.onAllNodesWithText("Meca").assertCountEquals(0)
    }

    @Test
    fun `the undo bar under a battle in a game steps back in the battle, and leaves the game alone`() {
        app = device.start(game(seats = 3) { endTurn() }, Screen.Combat)
        show()
        intoBattle()
        val acts = app.session.state.value?.log?.records?.size
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onNodeWithText("Redo").assertIsNotEnabled()

        compose.onNodeWithText("Ben rolls 1 die").performClick()
        compose.onNodeWithText("Undo: Attacker rolled").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ben rolls 1 die").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(acts, app.session.state.value?.log?.records?.size) }

        compose.back()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }
}
