package orrery.app.ui.setup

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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var started: List<GameEvent> = emptyList()
    private val created get() = started.filterIsInstance<GameCreated>().single()

    @Before
    fun open() = compose.setContent { OrreryTheme { SetupScreen({ started = it }, {}) } }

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
}
