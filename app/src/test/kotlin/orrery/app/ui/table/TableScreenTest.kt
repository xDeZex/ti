package orrery.app.ui.table

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_INSET
import orrery.app.PHONE_SIDEWAYS
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.assertGrouped
import orrery.app.assertInReach
import orrery.app.assertOneBrass
import orrery.app.assertWhole
import orrery.app.ui.design.MORE_BELOW
import orrery.app.ui.design.THEIR_TURN
import orrery.game.clock.timeSinceLastAct
import orrery.game.event.PassedSet
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.game.round.endTurn
import orrery.game.round.finishStatus
import orrery.game.round.pass
import orrery.game.round.pick
import orrery.game.round.startActionPhase
import orrery.store.TableLook
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game

/** Many phones in use are this wide, with their bars taken off. */
private const val NARROW_PHONE = "w360dp-h720dp-port-420dpi"

/** The table view has no frame around it, so it shows the undo bar and the file's problem itself. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class TableScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    @Test
    fun `an act is undone and redone from the table view`() {
        val app = device.start(game(seats = 3) { endTurn() }, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Undo: Anna ended turn").performClick()
        compose.onNodeWithText("Redo: Anna ended turn").performClick()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }

    @Test
    fun `end turn gives the turn on, and who is next stands under the name`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Next: Ben").assertHasNoClickAction()
        compose.onNodeWithText("End turn").performClick()
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
        compose.onNodeWithText("Undo: Anna ended turn").assertIsDisplayed()
    }

    /** Of the largest: the lists have the name too. */
    private fun nameColor(): Color {
        val results = mutableListOf<TextLayoutResult>()
        val names = compose.onAllNodesWithText("Anna", useUnmergedTree = true)
        repeat(names.fetchSemanticsNodes().size) { index ->
            names[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        }
        return results.maxBy { it.size.height }.layoutInput.style.color
    }

    @Test
    fun `by day the name of the active player has the colour of the text, at night it is brass`() {
        val app = device.start(game(seats = 3), Screen.Table)
        lateinit var colors: ColorScheme
        compose.setContent {
            Shell(app)
            StillTheme(day = app.theme == Theme.Day) { colors = MaterialTheme.colorScheme }
        }
        assertEquals(colors.primary, nameColor())
        compose.runOnIdle { app.chooseTheme(Theme.Day) }
        compose.waitForIdle()
        assertEquals(colors.onSurface, nameColor())
    }

    @Test
    fun `a whole round is played without leaving the table view`() {
        val app = device.start(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) }, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Start action phase").performClick()
        compose.onNodeWithText("Play Leadership").performClick()
        compose.onNodeWithText("Everyone's done").performClick()
        compose.onNodeWithText("End turn").performClick()
        app.session.perform { listOf(ANNA, BEN, CLEO).map { PassedSet(it, passed = true) } }
        compose.onNodeWithText("Status phase").performClick()
        compose.onNodeWithText("Undo: Status phase").assertIsDisplayed()
    }

    /** Two on each long edge and one on each short one, so every direction has its turn. */
    @Test
    fun `in the flat view every player ends their own turn, whichever way their tile is turned`() {
        val app = device.start(game(seats = 8), Screen.Table)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Flat").performClick()

        val names = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn", "Greta", "Hugo")
        names.forEach { name ->
            compose.onNodeWithText("End turn").performClick()
            compose.onNodeWithText("Undo: $name ended turn").assertIsDisplayed()
        }
    }

    /** Eight seats take all four edges of a tablet. */
    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view the middle faces the active player, whose turn moves round the table`() {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }

        val faced = (1..8).map {
            val player = passButton().quarterTurns()
            assertEquals(player, middle().quarterTurns())
            compose.onNodeWithText("End turn").performClick()
            player
        }
        assertEquals(listOf(2, 2, 2, 3, 0, 0, 0, 1), faced)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the middle turned by hand stays so until the turn moves on`() {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(TableLook(flat = true, turn = 3))
        compose.setContent { Shell(app) }
        assertEquals(2, middle().quarterTurns())

        compose.onNodeWithContentDescription("Turn the middle").performClick()
        assertEquals(3, middle().quarterTurns())

        compose.onNodeWithText("End turn").performClick()
        assertEquals(2, middle().quarterTurns())
    }

    /** Eight seats: three along the top, one at the right, three along the bottom, one at the left. */
    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view the panel faces whoever the table waits for`() {
        val app = device.start(game(seats = 8, startIn = Phase.Strategy) { pick(1, 2, 3) }, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        fun panel() = compose.onNodeWithContentDescription("Leave table view").quarterTurns()
        assertEquals(3, panel(), "Dan picks")

        compose.onNodeWithContentDescription("Turn the middle").performClick()
        assertEquals(0, panel())

        app.session.perform { listOf(PhaseEntered(Phase.Status)) }
        compose.waitForIdle()
        assertEquals(2, panel(), "Anna is the speaker")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view the advice against a pass faces whoever passes`() {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }

        passButton().performClick()

        assertEquals(2, compose.onNodeWithText("Anyway").quarterTurns())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `lying flat, who is next is said in the next one's tile and in the middle`() {
        val app = device.start(game(seats = 3), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Next", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Next: Ben").assertExists()
    }

    @Test
    fun `lying flat on a phone, only the next one's tile says who is next`() {
        val app = device.start(game(seats = 3), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Next", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Next: Ben").assertDoesNotExist()
    }

    @Test
    fun `outside the turns a line says who leads and how far it is`() {
        val state = game(seats = 3, startIn = Phase.Strategy) { points(BEN, 4) }
        val app = device.start(state, Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("To 10: Ben 4 · Anna 0 · Cleo 0").assertIsDisplayed()
    }

    /** Ben's 1 comes before Anna's 2, so he stands first. */
    private fun dealtOutOfOrder() = game(seats = 3, startIn = Phase.Strategy) {
        pick(2, 1, 5, 4, 3, 8)
        startActionPhase()
        play(1)
        everyonesDone()
        endTurn()
    }

    @Test
    fun `standing, the seats are in initiative order with their strategy cards, the used ones marked`() {
        val app = device.start(dealtOutOfOrder(), Screen.Table)
        compose.setContent { Shell(app) }
        val tiles = compose.onAllNodes(hasContentDescription("points", substring = true)).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.ContentDescription].first() }
        assertEquals(
            listOf(
                "Ben, 0 points, 1 Leadership (used), 3 Politics",
                "Anna, their turn, 0 points, 2 Diplomacy, 4 Construction",
                "Cleo, next, 0 points, 5 Trade, 8 Imperial",
            ),
            tiles,
        )
        assertNumbers()
    }

    /** The card to play of whoever has the turn has its number too. */
    private fun assertNumbers() = listOf("1", "2", "3", "4", "5", "8").forEach {
        compose.onAllNodesWithText(it, useUnmergedTree = true).onFirst().assertExists()
    }

    @Test
    fun `lying flat, every tile has its player's strategy cards`() {
        val app = device.start(dealtOutOfOrder(), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        assertNumbers()
        compose.onNodeWithContentDescription("1 Leadership (used)", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `Score and Combat are one tap from the table view on a tablet, and back leads to it`() {
        val app = device.start(eightToPlay(), Screen.Table)
        compose.setContent { Shell(app) }
        for (look in listOf(TableLook(), TableLook(flat = true))) {
            compose.runOnIdle { app.chooseTable(look) }
            for ((name, screen) in listOf("Score" to Screen.Score, "Combat" to Screen.Combat)) {
                compose.onNodeWithText(name).assertInReach().performClick()
                compose.runOnIdle {
                    assertEquals(screen, app.navigator.current)
                    app.navigator.back()
                    assertEquals(Screen.Table, app.navigator.current)
                }
            }
        }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `they are there in words too when the panel of a flat tablet is turned sideways`() {
        val app = device.start(game(seats = 6, startIn = Phase.Strategy) { pick(1, 2) }, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        listOf("Score", "Combat").forEach { compose.onNodeWithText(it).assertInReach() }
    }

    @Test
    fun `on a phone that lies flat they are behind More`() = behindMore(TableLook(flat = true))

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `and on one on its side`() = behindMore(TableLook())

    private fun behindMore(look: TableLook) {
        val app = device.start(eightToPlay(), Screen.Table)
        app.chooseTable(look)
        compose.setContent { Shell(app) }
        for ((name, screen) in listOf("Score" to Screen.Score, "Combat" to Screen.Combat)) {
            val turns = compose.onNodeWithContentDescription("More").assertInReach().quarterTurns()
            compose.onNodeWithContentDescription("More").performClick()
            assertEquals(turns, compose.onNodeWithText(name).quarterTurns(), "the menu faces another player")
            compose.onNodeWithText(name).performClick()
            compose.runOnIdle {
                assertEquals(screen, app.navigator.current)
                app.navigator.back()
            }
        }
    }

    private fun eightToPlay() = game(seats = 8, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
    }

    private fun middle() = compose.onNodeWithText("Round 1")

    private fun passButton() = compose.onNodeWithText("Pass")

    @Test
    fun `the way the table view lies is still there after a restart`() {
        val app = device.start(game(seats = 5), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Flat").performClick()
        repeat(2) { compose.onNodeWithContentDescription("Turn the middle").performClick() }
        compose.onNodeWithContentDescription("Shift the seats").performClick()

        assertEquals(TableLook(flat = true, shift = 1, turn = 2), device.start().table)
    }

    @Test
    fun `in the flat view on a phone the way out and undo are in reach whichever way the middle is turned`() =
        flatControlsInReach()

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `the system bars take nothing of the flat view's controls`() = flatControlsInReach()

    @Test
    @Config(qualifiers = TABLET)
    fun `in the flat view on a tablet the way out and undo are in reach, too`() = flatControlsInReach()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `in the flat view on a phone the longest card to play breaks between words only`() {
        val state = game(seats = 5, startIn = Phase.Strategy) {
            pick(4, 5, 6, 7, 8)
            startActionPhase()
        }
        val app = device.start(state, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        val layout = compose.onNodeWithText("Play Construction", useUnmergedTree = true).textLayout()
        assertEquals("Play Construction", layout.lines().joinToString(""))
        assertTrue(layout.lines().all { it.trim() in listOf("Play Construction", "Play", "Construction") })
    }

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `with eight seats on a phone the active tile holds all its player can do`() = actsInTheirTile(8)

    @Test
    @Config(qualifiers = NARROW_PHONE)
    fun `on a narrow phone the active tile holds it, too`() = actsInTheirTile(8)

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun `two cards to play fit the tile as well`() = actsInTheirTile(4)

    @Test
    @Config(qualifiers = TABLET)
    fun `with eight seats on a tablet the active tile holds all its player can do`() = actsInTheirTile(8)

    /** Round the whole table, so on every edge. */
    private fun actsInTheirTile(seats: Int) {
        val state = game(seats, startIn = Phase.Strategy) {
            pick(*(1..if (seats <= 4) seats * 2 else seats).toList().toIntArray())
            startActionPhase()
        }
        val app = device.start(state, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app) }
        repeat(seats) {
            val tile = compose.onNode(hasStateDescription(THEIR_TURN)).fetchSemanticsNode().boundsInRoot
            val plays = compose.onAllNodes(hasText("Play ", substring = true) and hasClickAction())
            plays.assertCountEquals(if (seats <= 4) 2 else 1)
            val acts = List(plays.fetchSemanticsNodes().size) { plays[it] } + passButton() +
                compose.onNodeWithText("End turn")
            acts.forEach { act ->
                act.assertInReach()
                val inside = act.fetchSemanticsNode().boundsInRoot
                assertEquals(inside, inside.intersect(tile))
            }
            listOf("Leave table view", "Stand", "Shift the seats", "Turn the middle").forEach {
                compose.onNodeWithContentDescription(it).assertInReach()
            }
            compose.onNodeWithText("End turn").performClick()
        }
    }

    @Test
    fun `a second tap within the handover does not end the next player's turn`() = oneActOfTwoTaps(game(seats = 3))

    @Test
    fun `nor the next turn of a seat that is alone in the round`() =
        oneActOfTwoTaps(game(seats = 3) { repeat(2) { pass() } })

    private fun oneActOfTwoTaps(played: Script) {
        val app = device.start(played, Screen.Table)
        compose.setContent { Shell(app) }
        for (look in listOf(TableLook(), TableLook(flat = true))) {
            compose.runOnIdle { app.chooseTable(look) }
            compose.waitForIdle()
            val before = app.session.state.value!!.log.liveActs.size
            compose.mainClock.autoAdvance = false
            repeat(2) {
                compose.onNodeWithText("End turn").performClick()
                compose.mainClock.advanceTimeByFrame()
            }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals(1, app.session.state.value!!.log.liveActs.size - before)
        }
    }

    @Test
    fun `after a strategy card there is none to play in the same turn`() {
        val played = eightToPlay().apply {
            play(1)
            everyonesDone()
        }
        val app = device.start(played, Screen.Table)
        compose.setContent { Shell(app) }
        compose.onAllNodesWithText("Play ", substring = true).assertCountEquals(0)
    }

    @Test
    fun `outside a turn the stage bar still says round and phase, standing and flat`() {
        for (phase in Phase.entries) {
            for (flat in listOf(false, true)) {
                current = Device().start(inPhase(phase), Screen.Table)
                current!!.chooseTable(TableLook(flat = flat, turn = if (flat) 1 else 0))
                if (!shown) compose.setContent { Shell(current!!) }
                shown = true
                compose.waitForIdle()
                if (phase == Phase.Action && flat) {
                    compose.onNodeWithText("Round 1").assertIsDisplayed()
                    compose.onNodeWithText("Action 0 min").assertIsDisplayed()
                } else {
                    compose.onNodeWithContentDescription("Round 1, ${phase.name} phase").assertIsDisplayed()
                }
                compose.assertOneBrass()
                // The panels of the other phases belong to their own screens.
                if (phase == Phase.Action) compose.assertGrouped()
            }
        }
    }

    private fun inPhase(phase: Phase) = when (phase) {
        Phase.Strategy -> game(seats = 3, startIn = Phase.Strategy)
        Phase.Action -> game(seats = 3)
        Phase.Status -> game(seats = 3) { everyonePasses() }
        Phase.Agenda -> game(seats = 3) { agendaPhase() }
    }

    private var current by mutableStateOf<AppState?>(null)
    private var shown = false

    private fun TextLayoutResult.lines() =
        (0 until lineCount).map { layoutInput.text.text.substring(getLineStart(it), getLineEnd(it)) }

    private fun flatControlsInReach() {
        var app by mutableStateOf(device.start())
        compose.setContent { Shell(app) }
        for (seats in listOf(6, 8)) {
            app = Device().start(midRound(seats), Screen.Table)
            app.chooseTable(TableLook(flat = true))
            repeat(4) { turn ->
                compose.waitForIdle()
                assertEquals(turn, app.table.turn)
                listOf("Leave table view", "Stand", "Shift the seats", "Turn the middle").forEach {
                    compose.onNodeWithContentDescription(it).assertInReach()
                }
                // Where the middle is narrow its bar only says what it takes back.
                val undo = "Undo: Ben passed"
                compose.onNode(hasText(undo) or hasContentDescription(undo)).assertInReach()
                compose.onNodeWithText("Redo").assertInReach()
                compose.onNodeWithContentDescription("Turn the middle").performClick()
            }
        }
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side stands, and lies again when it is turned back`() = standsWithoutRoom()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `the system bars take nothing of a standing phone's buttons`() = standsWithoutRoom()

    private fun standsWithoutRoom() {
        val app = device.start(midRound(6), Screen.Table)
        val lying = TableLook(flat = true, shift = 1, turn = 1)
        app.chooseTable(lying)
        compose.setContent { Shell(app) }

        assertFalse(compose.onAllNodesWithText("Cleo").onFirst().textLayout().hasVisualOverflow, "the name is cut")
        listOf(
            "Leave",
            "Pause",
            "Politics",
            "Pass",
            "End turn",
            "Undo: Ben passed",
            "Redo",
        ).forEach {
            compose.onNodeWithText(it).assertInReach()
        }
        listOf("Flat", "Stand", "Rotate", "Seats").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("Pause").performClick()
        compose.onNodeWithText("Resume").assertInReach()
        compose.onNodeWithText("Leave").performClick()
        assertEquals(Screen.Now, app.navigator.current)
        assertEquals(lying, app.table)
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on a phone on its side the row of whoever has the turn is whole`() = activeRowStaysWhole()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET, fontScale = 1.3f)
    fun `with the system bars and a large font it is whole, too`() = activeRowStaysWhole()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `the table view opens with the last seat's row in sight`() {
        val app = device.start(eightToPlay().apply { repeat(7) { endTurn() } }, Screen.Table)
        compose.setContent { Shell(app) }
        compose.onNode(hasStateDescription(THEIR_TURN)).assertWhole()
    }

    /** Once round the largest table and on to the top again, and back by undo. */
    private fun activeRowStaysWhole() {
        val app = device.start(eightToPlay(), Screen.Table)
        compose.setContent { Shell(app) }
        repeat(9) {
            compose.onNode(hasStateDescription(THEIR_TURN)).assertWhole()
            compose.onNodeWithText("End turn").performClick()
        }
        compose.onNodeWithText("Undo: Anna ended turn").performClick()
        compose.onNodeWithText("Undo: Hugo ended turn").performClick()
        compose.onNode(hasStateDescription(THEIR_TURN)).assertWhole()
    }

    private fun SemanticsNodeInteraction.textLayout() = mutableListOf<TextLayoutResult>().also { results ->
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    }.single()

    @Test
    fun `the clock runs for whoever has the turn and stands still while paused`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        minutes(12)
        compose.onNodeWithText("End turn").performClick()
        minutes(65)
        compose.onNodeWithText("Pause").performClick()
        minutes(30)
        compose.onAllNodesWithText("Paused").assertCountEquals(2)
        compose.onNodeWithText("Resume").performClick()
        minutes(1)
        compose.onNodeWithText("Action 1 h 18").assertIsDisplayed()
        // Without a timer nobody asked how long each player has taken.
        compose.onAllNodesWithText("12 min").assertCountEquals(0)
        compose.onAllNodesWithText("1 h 06").assertCountEquals(0)
        compose.onNodeWithContentDescription("Anna, 0 points", substring = true).assertExists()
    }

    @Test
    fun `beside the round the bar says how long this round's phase has run`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        minutes(12)
        repeat(3) { app.session.perform { pass() } }
        app.session.perform { finishStatus(Phase.Strategy) }
        repeat(6) { app.session.perform { pick(setup.ruleset.strategyCards().first { it.id !in round.picks }.id) } }
        app.session.perform { startActionPhase() }
        minutes(2)

        compose.onNodeWithText("Round 2", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Action 2 min").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `a phone on its side shows that more seats are below`() {
        device.start(game(seats = 6), Screen.Table).also { app -> compose.setContent { Shell(app) } }

        compose.onNodeWithTag(MORE_BELOW, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Finn").performScrollTo()
        compose.onNodeWithTag(MORE_BELOW, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `where every seat is in sight nothing says there is more`() {
        device.start(game(seats = 3), Screen.Table).also { app -> compose.setContent { Shell(app) } }

        compose.onNodeWithTag(MORE_BELOW, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a pause is over once the game goes on elsewhere`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Pause").performClick()
        app.session.perform { endTurn() }
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
    }

    @Test
    fun `time away is left out when the table says so, and asked for once`() {
        device.start(game(seats = 3), Screen.Table)
        device.clock.time += 8 * 60 * 60_000L
        val app = device.start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Away for 8 h 00. Count that time?").assertIsDisplayed()
        compose.onNodeWithText("Anna had the move.").assertIsDisplayed()
        compose.onNodeWithText("Leave it out").performClick()
        compose.onNodeWithText("Action 0 min").assertIsDisplayed()
        compose.onNodeWithText("Undo: Left out 480 min").assertIsDisplayed()
        assertEquals(0, app.session.state.value!!.game.timeSinceLastAct(device.clock.time))
    }

    @Test
    fun `counting the time away writes nothing`() {
        device.start(game(seats = 3), Screen.Table)
        device.clock.time += 8 * 60 * 60_000L
        val app = device.start()
        compose.setContent { Shell(app) }
        val before = app.session.state.value!!.log

        compose.onNodeWithText("Count it").performClick()
        compose.onNodeWithText("Count it").assertDoesNotExist()
        assertEquals(before, app.session.state.value!!.log)
        assertEquals(8 * 60 * 60_000L, app.session.state.value!!.game.timeSinceLastAct(device.clock.time))
    }

    @Test
    fun `a long turn with the game in sight is not asked about`() {
        val app = device.start(game(seats = 3), Screen.Table)
        compose.setContent { Shell(app) }

        minutes(25)
        compose.onAllNodesWithText("Count that time", substring = true).assertCountEquals(0)
    }

    /** Both clocks: the one the game is timed by and the one the screen looks again by. */
    private fun minutes(count: Int) {
        device.clock.time += count * 60_000L
        compose.mainClock.advanceTimeBy(10_000)
    }

    @Test
    fun `a game that cannot be changed says why on the table view`() {
        device.start(game(seats = 3), Screen.Table)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }

        compose.onNodeWithText("cannot be changed", substring = true).assertIsDisplayed()
    }
}

/** How far the node is turned clockwise on the screen, from where its own left to right points. */
internal fun SemanticsNodeInteraction.quarterTurns(): Int {
    val coordinates = fetchSemanticsNode().layoutInfo.coordinates
    val along = coordinates.localToRoot(Offset(100f, 0f)) - coordinates.localToRoot(Offset.Zero)
    return (atan2(along.y, along.x) / (PI.toFloat() / 2)).roundToInt().mod(4)
}
