package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.agenda.Choice
import orrery.game.agenda.playRider
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.store.TableLook
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.vote

/** A game with a line this app cannot read drops every act, so none is offered. */
@RunWith(RobolectricTestRunner::class)
class ReadOnlyTest {
    @get:Rule
    val compose = createComposeRule()

    private var app by mutableStateOf<AppState?>(null)

    private fun damaged(play: Script, screen: Screen.InGame = Screen.Now): AppState {
        val device = Device()
        device.start(play, screen)
        device.damageOpenGame()
        return device.start()
    }

    /**
     * What can be tapped or is asked for, of the texts of each of the [moments]; each text matches a part, and one that
     * starts in lower case is a hint. Each is first seen in the whole game, so that a text nobody shows cannot pass.
     */
    private fun offered(moments: Map<String, Pair<Script, List<String>>>, screen: Screen.InGame, look: TableLook) {
        compose.setContent { app?.let { key(it) { Shell(it) } } }
        val found = moments.flatMap { (name, moment) ->
            val (play, texts) = moment
            fun seen(next: AppState): List<String> {
                next.chooseTable(look)
                app = next
                compose.waitForIdle()
                return texts.filter { text ->
                    val words = hasText(text, substring = true)
                    val node = if (text.first().isLowerCase()) words else words and hasClickAction()
                    compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty()
                }
            }
            assertEquals(texts, seen(Device().start(play, screen)), name)
            seen(damaged(play, screen)).map { "$name: $it" }
        }
        assertTrue(found.isEmpty(), found.joinToString("\n"))
    }

    private val turn get() = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
    }

    private fun status(done: Int) = game(seats = 3) {
        everyonePasses()
        StatusStep.entries.take(done).forEach { step -> act { finishStep(step) } }
    }

    private val ballot get() = game(seats = 3) {
        agendaPhase()
        openAgenda("Test motion")
    }

    private val turnActs = listOf("End turn", "Pass", "Play ")

    private fun moments() = mapOf(
        "picking" to (game(seats = 3, startIn = Phase.Strategy) to listOf("picks a strategy card")),
        "picked" to (
            game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) } to listOf("Start action phase")
            ),
        "a turn" to (turn to turnActs),
        "secondaries" to (turn.apply { play(1) } to listOf("Everyone's done")),
        "scoring" to (status(done = 0) to listOf("Scoring done", "reveal an objective")),
        "reveal" to (status(done = 1) to listOf("Reveal objective", "steps at the table")),
        "at the table" to (status(done = 2) to listOf("All done")),
        "an agenda to find" to (game(seats = 3) { agendaPhase() } to listOf("that was read out")),
        "a ballot" to (ballot to listOf("Abstain", "Cast", "n outcome")),
        "a result" to (
            ballot.apply {
                vote(Choice.For, 3)
                vote(Choice.Against, 1)
                vote(Choice.For, 1)
            } to listOf("Record For")
            ),
    )

    private fun undoBar() = mapOf("a turn" to (turn to listOf("Undo", "Redo")))

    @Test
    @Config(qualifiers = PHONE)
    fun `the dock of Now offers no act`() = offered(moments(), Screen.Now, TableLook())

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `nor on a phone on its side`() = offered(moments(), Screen.Now, TableLook())

    @Test
    @Config(qualifiers = TABLET)
    fun `the table view offers none, standing`() =
        offered(mapOf("a turn" to (turn to turnActs + "Pause")), Screen.Table, TableLook())

    @Test
    @Config(qualifiers = TABLET)
    fun `nor lying flat`() =
        offered(mapOf("a turn" to (turn to turnActs + "Pause")), Screen.Table, TableLook(flat = true))

    @Test
    @Config(qualifiers = PHONE)
    fun `Now has no undo bar`() = offered(undoBar(), Screen.Now, TableLook())

    @Test
    @Config(qualifiers = TABLET)
    fun `nor has the table view, standing`() = offered(undoBar(), Screen.Table, TableLook())

    @Test
    @Config(qualifiers = TABLET)
    fun `nor lying flat on the table`() = offered(undoBar(), Screen.Table, TableLook(flat = true))

    @Test
    @Config(qualifiers = PHONE)
    fun `a finished game still leads to its summary`() {
        val app = damaged(game(seats = 3) { endGame(BEN) })
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Game summary").assertIsDisplayed().performClick()
        compose.onNodeWithText("Game summary").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `who is not asked to vote is told why, and cannot be voted for`() {
        val app = damaged(ballot.apply { act { playRider(BEN, Choice.For, bars = true) } })
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Ben played a rider", substring = true).performScrollTo().assertIsDisplayed()
            .assertHasNoClickAction()
        compose.onNodeWithText("Ben votes anyway").assertDoesNotExist()
    }

    /** On a tablet the whole ballot stands in the dock, which such a game does not have. */
    @Test
    @Config(qualifiers = TABLET)
    fun `a ballot on a tablet still says what was predicted`() {
        val app = damaged(ballot.apply { act { playRider(BEN, Choice.For, bars = true) } })
        compose.setContent { Shell(app) }

        compose.onNodeWithText("Ben predicts For", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a card that was taken still says by whom`() {
        val app = damaged(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2) })
        compose.setContent { Shell(app) }

        compose.onNodeWithContentDescription("1 Leadership, taken by Anna").assertIsDisplayed()
            .assertHasNoClickAction()
        compose.onNodeWithContentDescription("3 Politics").assertIsDisplayed().assertHasNoClickAction()
    }
}
