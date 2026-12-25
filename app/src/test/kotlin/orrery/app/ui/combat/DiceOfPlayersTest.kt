package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Ending
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG
import orrery.testkit.Script

/** Whose the dice are, those of a card, and the winner: with the system's animations off, as on some phones. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DiceOfPlayersTest {
    @get:Rule
    val compose = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    private val fleets = Matchup(
        attacker = Party(faction = FactionId("l1z1x"), counts = mapOf(UnitType.Dreadnought to 2)),
        defender = Party(faction = FactionId("sol"), counts = mapOf(UnitType.Cruiser to 1)),
    )
    private val game = createGame(
        defaultSeats(3).mapIndexed { index, seat ->
            seat.copy(
                name = listOf("Anna", "Ben", "Cleo")[index],
                faction = listOf("l1z1x", "sol").getOrNull(index)?.let(::FactionId),
            )
        },
        BASE_GAME,
    )

    private var course by mutableStateOf(Course(checkNotNull(fleets.fight(CATALOG, seed = 3))))

    private fun show() {
        val state = Script(game).state
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, course, { course = it }, seed = { 4 }, onDone = {}, onBack = {}, game = state)
            }
        }
        compose.mainClock.autoAdvance = false
    }

    private fun shows(text: String) =
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun described(text: String) =
        compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()

    private fun rolling(who: String) = described("$who. Rolling")

    @Test
    fun `whoever rolls goes by name, on the button and by the dice`() {
        show()
        compose.onNode(hasText("Anna rolls 2 dice") and hasClickAction()).assertExists()
        compose.showing { course = course.act(course.now.rolling(course.now.step as FightStep.Roll)) }
        assertTrue(rolling("Anna (attacker)"))
        assertTrue(shows("Show all"))
        compose.mainClock.advanceTimeBy(DieRoll(2).duration + 200L)
        assertEquals(false, rolling("Anna (attacker)"))
        assertEquals(false, shows("Show all"))
    }

    @Test
    fun `the dice of a card tumble too, and say nothing before they lie, but nothing waits for them`() {
        show()
        compose.showing { course = course.act(course.now.playing(Side.Defender, Play.FreeRoll(Side.Defender, 2, 6))) }
        assertTrue(described("Dice of the card: Rolling"))
        assertEquals(false, shows("with 6 or more"))
        compose.onNode(hasText("Anna rolls 2 dice") and hasClickAction()).assertExists()
        compose.mainClock.advanceTimeBy(DieRoll(2).duration + 200L)
        assertEquals(false, described("Dice of the card: Rolling"))
        assertTrue(shows("with 6 or more"))
    }

    @Test
    fun `in fast nothing tumbles`() {
        course = course.copy(fast = true)
        show()
        compose.showing { course = course.act(course.now.playing(Side.Defender, Play.FreeRoll(Side.Defender, 2, 6))) }
        assertEquals(false, described("Dice of the card: Rolling"))
        assertTrue(shows("with 6 or more"))
    }

    @Test
    fun `the winner is named by player, and the way on waits for nothing`() {
        while (course.now.ending == null) {
            val now = course.now
            val step = now.step
            course = course.act(if (step is FightStep.Roll) now.rolling(step) else now.taking(now.suggestion()))
        }
        val winner = if ((course.now.ending as Ending.Won).side == Side.Attacker) "Anna" else "Ben"
        show()
        compose.onNodeWithText("$winner wins").assertExists()
        compose.onNode(hasText("Done") and hasClickAction()).assertExists()
    }
}
