package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.taking
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.testkit.CATALOG

/** The words on Direct Hit take no room from the acts beside them. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class DirectHitRoomTest {
    @get:Rule
    val compose = createComposeRule()

    private val dreadnoughts = Party(FactionId("l1z1x"), mapOf(UnitType.Dreadnought to 2), bonus = 10)

    /** Both have sustained, and round 2 is not rolled yet. */
    private fun secondRound(): Course {
        val fleets = Matchup(attacker = dreadnoughts, defender = dreadnoughts.copy(faction = FactionId("sol")))
        return generateSequence(Course(checkNotNull(fleets.fight(CATALOG, 1)))) {
            if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
        }.first { it.now.round == 2 }
    }

    private fun keepTheirSize(scrolls: Boolean) {
        val app = Device().start(gameOfFactions(), Screen.Combat)
        app.combat.begin(checkNotNull(app.session.state.value).id, secondRound())
        app.navigator.open(Screen.Fight)
        compose.setContent { Shell(app) }
        // There is no height for both hints.
        compose.onNodeWithText("Hold the button to shake the dice").assertDoesNotExist()
        // The height may not hold them all at once, but none is squeezed.
        listOf("Direct Hit still possible", "Retreat", "Play a card").forEachIndexed { index, text ->
            val node = compose.onNodeWithText(text)
            val laid = node.fetchSemanticsNode()
            val least = with(laid.layoutInfo.density) { 47.5.dp.toPx() }
            assertTrue(laid.size.width >= least, "$text is ${laid.size}")
            if (index == 0) {
                compose.assertWordsWhole(text)
            } else {
                (if (scrolls) node.performScrollTo() else node).assertInReach()
            }
        }
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS, fontScale = 1.3f)
    fun `on a small phone on its side with large text`() = keepTheirSize(scrolls = false)

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS, fontScale = LARGEST_TEXT)
    fun `with the largest text`() = keepTheirSize(scrolls = true)
}
