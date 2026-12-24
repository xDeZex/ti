package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.combat.Ending
import orrery.combat.FightCommand
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.standing
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HoldingFireTest {
    @get:Rule
    val compose = createComposeRule()

    private val battery = Party(counts = mapOf(UnitType.Cruiser to 1, UnitType.Pds to 1))
    private var course by mutableStateOf(
        Course(checkNotNull(Matchup(attacker = battery, defender = battery).fight(CATALOG, seed = 1))),
    )

    private fun show() = compose.setContent {
        StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 99 }, onDone = {}, onBack = {}) }
    }

    @Test
    fun `each side fires or holds its fire, in Fast too`() {
        course = course.copy(fast = true)
        show()
        compose.onNodeWithText("Attacker rolls 1 cannon die").assertExists()
        compose.onNodeWithText("Hold fire").performClick()
        compose.onNodeWithText("Defender rolls 1 cannon die").performClick()
        val now = compose.runOnIdle { course.now }
        assertEquals(listOf(Side.Defender to RollType.SpaceCannon), now.salvos.map { it.side to it.roll })
        compose.onAllNodesWithText("Hold fire").assertCountEquals(0)
    }

    @Test
    fun `when cannon leave nobody to fight, the ending says so`() {
        val gone = Play.Destroy(Side.Defender, course.now.standing(Side.Defender).map { it.id }.toSet())
        val held = Play.HoldFire(Side.Defender)
        val fired = course.act(playing(course, gone)).let { it.act(playing(it, Play.HoldFire(Side.Attacker))) }
        course = fired.act(playing(fired, held))
        show()
        assertEquals(Ending.NoCombat(Side.Attacker), course.now.ending)
        compose.onNodeWithText("No combat took place").assertExists()
        compose.onAllNodesWithText("Attacker wins").assertCountEquals(0)
    }

    private fun playing(course: Course, play: Play) = FightCommand.Play(course.now.moment, Side.Attacker, play)
}
