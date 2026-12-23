package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.catalog.ObjectiveId
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.activeSeat
import orrery.game.round.stepsToDo
import orrery.game.score.points
import orrery.game.score.unrevealed
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.game

/** The whole road: taps, the log, the file, and a new process. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class PlayTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    private val game: GameState get() = checkNotNull(app.session.state.value).game

    /** A row of Tools, which a phone may have below the fold. */
    private fun row(name: String) = compose.onNodeWithText(name).performScrollTo()

    @Test
    fun `a game is played, undone and found again after a restart`() {
        compose.setContent { Shell(app) }
        compose.tapAsShown("New game")
        compose.onNodeWithContentDescription("3 players").performClick()
        compose.tapAsShown("Start")
        for (card in listOf("8 Imperial", "2 Diplomacy", "3 Politics", "4 Construction", "5 Trade", "1 Leadership")) {
            compose.onNodeWithContentDescription(card).performScrollTo().performClick()
        }
        compose.onNodeWithText("Turn order").assertIsDisplayed()
        compose.tapAsShown("Start action phase")
        // Player 3 has Leadership, Player 2 Diplomacy, Player 1 Construction.
        compose.onNodeWithText("Next: Player 2").assertIsDisplayed()
        compose.tapAsShown("End turn")
        compose.onNodeWithText("Next: Player 1").assertIsDisplayed()

        compose.tapAsShown("Score")
        compose.onNodeWithContentDescription("2. Player 2 0").performClick()
        compose.onNodeWithContentDescription("Player 2 plus 1").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Player 2 has 1").assertIsDisplayed()
        compose.tapAsShown("Undo: Player 2 +1 VP")
        compose.onNodeWithContentDescription("Player 2 has 0").assertIsDisplayed()
        compose.tapAsShown("Redo: Player 2 +1 VP")

        app = device.start()
        compose.onNodeWithContentDescription("Player 2 has 1").performScrollTo().assertIsDisplayed()
        compose.tapAsShown("Now")
        compose.onNodeWithText("Next: Player 1").assertIsDisplayed()
        compose.tapAsShown("Undo: Player 2 +1 VP")
        compose.tapAsShown("Undo: Player 3 ended turn")
        compose.onNodeWithText("Next: Player 2").assertIsDisplayed()
    }

    @Test
    fun `playing Imperial leads to the objective it scores, and back to the followers`() {
        app = device.start(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(8, 2, 3, 4, 5, 6)
                startActionPhase()
            },
        )
        compose.setContent { Shell(app) }
        while (game.activeSeat() != ANNA) compose.tapAsShown("End turn")
        compose.tapAsShown("Play Imperial")
        compose.tapAsShown("Score objectives")
        scoreFirstObjective()
        compose.tapAsShown("Now")
        compose.tapAsShown("Everyone's done")
        compose.onNodeWithText("Score objectives").assertDoesNotExist()
    }

    @Test
    fun `the status phase is scored and revealed in without leaving Now, and one undo takes the card back`() {
        val first = game(seats = 3).state.unrevealed().first()
        app = device.start(
            game(seats = 3) {
                reveal(first.id)
                everyonePasses()
            },
        )
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Anna: ${first.name}").performScrollTo().performClick()
        assertEquals(first.vp, game.points(ANNA))
        compose.tapAsShown("Scoring done")
        val next = revealNext()
        assertTrue(next in game.score.revealed)
        compose.onNodeWithText("All done: Round 2").assertIsDisplayed()
        compose.runOnIdle { app.session.undo() }
        assertFalse(next in game.score.revealed)
        assertTrue(StatusStep.RevealObjective in game.stepsToDo())
        compose.onNodeWithText("Reveal objective").assertIsDisplayed()
    }

    @Test
    fun `once the custodians are gone the status phase leads to the agendas and they to the next round`() {
        app = device.start(game(seats = 3) { everyonePasses() })
        compose.setContent { Shell(app) }
        compose.tapAsShown("Scoring done")
        revealNext()
        compose.onNodeWithText("All done: Round 2").assertIsDisplayed()
        compose.tapAsShown("Score")
        compose.onNodeWithContentDescription("1. Anna 0").performClick()
        compose.onNodeWithText("Custodians token").performScrollTo().performClick()
        compose.tapAsShown("Now")
        compose.tapAsShown("All done: Agenda phase")
        repeat(2) {
            compose.onNodeWithText("Agenda not listed").performScrollTo().performClick()
            compose.onNodeWithText("Open agenda").performClick()
            compose.onNodeWithText("Start round 2").assertDoesNotExist()
            repeat(3) { compose.onNodeWithText("Abstain").performClick() }
            compose.onNodeWithText("Record For").performScrollTo().performClick()
        }
        compose.tapAsShown("Start round 2")
        compose.onNodeWithContentDescription("Round 2, Strategy phase").assertIsDisplayed()
    }

    /** Turns up the first card left, through the search of the reveal step. */
    private fun revealNext(): ObjectiveId {
        val card = game.unrevealed().first()
        compose.tapAsShown("Reveal objective")
        compose.onNodeWithText("${card.name} · stage ${card.stage}").performScrollTo().performClick()
        return card.id
    }

    private fun scoreFirstObjective() {
        val objective = game.unrevealed().first()
        compose.onNodeWithText("Reveal an objective").performScrollTo().performClick()
        compose.onNodeWithText("${objective.name} · stage ${objective.stage}").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Anna: ${objective.name}").performScrollTo().performClick()
        assertEquals(objective.vp, game.points(ANNA))
    }

    @Test
    fun `every tool opens and leads back`() {
        app = device.start(game(seats = 3))
        compose.setContent { Shell(app) }
        for (tool in listOf("Table view", "Combat odds", "Reference", "Laws", "Timeline", "Seats")) {
            compose.tapAsShown("Tools")
            row(tool).performClick()
            compose.onNodeWithText("All games").assertDoesNotExist()
            compose.runOnIdle { app.navigator.back() }
            row("All games").assertIsDisplayed()
        }
    }

    @Test
    fun `the expedition is a tool only with Thunder's Edge`() {
        app = device.start(game(seats = 3), Screen.Tools)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Expedition").assertDoesNotExist()

        app = device.start(game(seats = 3, ruleset = BASE_GAME.copy(thundersEdge = true)), Screen.Tools)
        row("Expedition").performClick()
        compose.onNodeWithText("All games").assertDoesNotExist()
    }
}
