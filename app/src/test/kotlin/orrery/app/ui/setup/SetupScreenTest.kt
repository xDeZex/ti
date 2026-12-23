package orrery.app.ui.setup

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.test.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.ui.design.OrreryTheme
import orrery.game.PlayerColor
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var started: List<GameEvent> = emptyList()
    private var failure: String? = null
    private val created get() = started.filterIsInstance<GameCreated>().single()

    private val restoration = StateRestorationTester(compose)

    @Before
    fun open() = restoration.setContent { OrreryTheme { SetupScreen(CATALOG, emptyList(), ::start, {}) } }

    private fun start(events: List<GameEvent>): String? {
        started = events
        return failure
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun described(text: String) = compose.onNodeWithContentDescription(text).performScrollTo()

    @Test
    fun `one tap gives six players and ten points`() {
        tap("Start")
        assertEquals(6, created.seats.size)
        assertEquals(10, created.ruleset.vpTarget)
    }

    @Test
    fun `count, target, names and colours are taken over`() {
        tap("4 players")
        tap("14 points")
        described("Name of player 1").performTextReplacement(" Ada ")
        described("Name of player 2").performTextReplacement(" ")
        described("Colour of player 1: Red").performClick()
        described("Pink").performClick()
        compose.onNodeWithText("Start").performScrollTo().performClick()
        assertEquals(listOf("Ada", "Player 2", "Player 3", "Player 4"), created.seats.map { it.name })
        assertEquals(PlayerColor.Pink, created.seats.first().color)
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `what was entered survives the death of the process`() {
        tap("4 players")
        tap("14 points")
        described("Name of player 1").performTextReplacement("Ada")
        described("Colour of player 1: Red").performClick()
        described("Pink").performClick()
        described("Colour of player 2: Blue").performClick()
        restoration.emulateSavedInstanceStateRestore()
        described("Green").performClick()
        compose.onNodeWithText("Start").performScrollTo().performClick()
        assertEquals(4, created.seats.size)
        assertEquals("Ada", created.seats[0].name)
        assertEquals(listOf(PlayerColor.Pink, PlayerColor.Green), created.seats.take(2).map { it.color })
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `a game that did not start says why and keeps what was entered`() {
        failure = "The game was not saved."
        tap("4 players")
        described("Name of player 1").performTextReplacement("Ada")
        compose.onNodeWithText("Start").performScrollTo().performClick()
        compose.onNodeWithText("The game was not saved.").assertExists()
        compose.onNodeWithText("Ada").assertExists()
        assertEquals(4, created.seats.size)
    }
}
