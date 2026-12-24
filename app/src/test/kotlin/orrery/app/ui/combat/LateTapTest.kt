package orrery.app.ui.combat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.fightToTheEnd
import orrery.app.fromMore
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Fighter
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** Taps that come twice or late, and a phone that is turned: nothing happens that nobody meant. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LateTapTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)
    private var size by mutableStateOf<DpSize?>(null)
    private var done = 0

    private val now get() = compose.runOnIdle { checkNotNull(course).now }

    private fun party(vararg ships: Pair<orrery.catalog.UnitType, Int>, bonus: Int = 0) =
        Party(counts = mapOf(*ships), bonus = bonus)

    private fun show(attacker: Party, defender: Party, wanted: (Fight) -> Boolean = { true }) {
        val matchup = Matchup(attacker = attacker, defender = defender)
        val fight = (0L..5_000L).firstNotNullOf { seed -> matchup.fight(CATALOG, seed)?.takeIf(wanted) }
        course = Course(fight)
        compose.setContent {
            StillTheme {
                Box(size?.let { Modifier.size(it) } ?: Modifier) {
                    FightScreen(CATALOG, checkNotNull(course), {
                        course = it
                    }, seed = { 99 }, onDone = { done++ }, onBack = {})
                }
            }
        }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun stopClock() {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun placeOf(text: String): Offset = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.center

    private fun tapAt(place: Offset) = compose.onRoot().performTouchInput { click(place) }

    @Test
    fun `a double tap on Show all does not roll for the other side`() {
        show(party(Cruiser to 2), party(Cruiser to 2))
        stopClock()
        compose.tapAsShown("Attacker rolls 2 dice")
        compose.mainClock.advanceTimeBy(400)
        val place = placeOf("Show all")
        tapAt(place)
        compose.mainClock.advanceTimeBy(100)
        tapAt(place)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf(Side.Attacker), now.salvos.map { it.side }, "who has rolled")
    }

    @Test
    fun `a tap on Show all that comes as the last die lands does not put the battle away`() {
        show(party(Cruiser to 1), party(Cruiser to 1)) {
            it.announce(Side.Defender).roll().roll().ending == Ending.Retreated(Side.Defender)
        }
        course = checkNotNull(course).run { actInTurn(announcing(Side.Defender)) }
        compose.tapAsShown("Attacker rolls 1 die")
        stopClock()
        compose.tapAsShown("Defender rolls 1 die")
        compose.mainClock.advanceTimeBy(300)
        val place = placeOf("Show all")
        while (shows("Show all")) compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        tapAt(place)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(0, done, "times the battle was put away")
    }

    private fun openName() {
        show(party(Cruiser to 2), party(Cruiser to 2))
        compose.tapAsShown("Play a card")
        compose.tapDescribedAsShown("On the attacker's rolls: +1")
        compose.fromMore("Cards played")
        compose.tapAsShown("+1 on the attacker's rolls in round 1")
        compose.onNode(hasSetTextAction()).performTextInput("fighter p")
    }

    @Test
    fun `a double tap on the name of a card`() {
        openName()
        compose.onNodeWithText("Fighter Prototype").performTouchInput {
            click()
            click()
        }
        assertEquals("Fighter Prototype", now.plays.single().card)
    }

    @Test
    fun `two taps on the name of a card within one frame`() {
        openName()
        stopClock()
        val place = compose.onNodeWithText("Fighter Prototype")
        place.performTouchInput {
            click()
            click()
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals("Fighter Prototype", now.plays.single().card)
    }

    @Test
    fun `a double tap on Done of a battle leads to the odds and no further`() {
        val app = Device().start()
        compose.setContent { Shell(app) }
        compose.runOnIdle {
            app.navigator.home()
            app.navigator.open(Screen.Battle)
        }
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
        compose.tapAsShown("Start the battle")
        compose.tapAsShown("Fast")
        compose.fightToTheEnd()
        compose.onNodeWithText("Done").performTouchInput {
            click()
            click()
        }
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
    }

    @Test
    fun `two taps on Done of a battle within one frame`() {
        val app = Device().start()
        compose.setContent { Shell(app) }
        compose.runOnIdle {
            app.navigator.home()
            app.navigator.open(Screen.Battle)
        }
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
        compose.tapAsShown("Start the battle")
        compose.tapAsShown("Fast")
        compose.fightToTheEnd()
        stopClock()
        compose.onNodeWithText("Done").performTouchInput {
            click()
            click()
        }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `hits half placed and an open sheet stay when the phone is turned`() {
        val upright = DpSize(400.dp, 760.dp)
        val sideways = DpSize(760.dp, 360.dp)
        size = upright
        show(party(Cruiser to 3), party(Cruiser to 3)) {
            it.roll().roll().step == FightStep.TakeHits(Side.Attacker, 2)
        }
        compose.tapAsShown("Attacker rolls 3 dice")
        compose.tapAsShown("Defender rolls 3 dice")
        compose.tapDescribed("Attacker Cruiser I #1")
        compose.runOnIdle { size = sideways }
        compose.onNodeWithText("Attacker: 1 hit to take").assertExists()
        compose.onNodeWithText("Play a card").performClick()
        compose.runOnIdle { size = upright }
        compose.onNodeWithText("Played by").assertExists()
    }
}

/** The same with the system's animations off, when the dice tumble as ever. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class LateTapWithoutMotionTest {
    @get:Rule
    val compose = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    @Test
    fun `a tap on Show all that comes as the last die lands does not roll for the other side`() {
        val fleet = Party(counts = mapOf(Cruiser to 1))
        var course by mutableStateOf(
            Course(checkNotNull(Matchup(attacker = fleet, defender = fleet).fight(CATALOG, seed = 1))),
        )
        compose.setContent {
            StillTheme { FightScreen(CATALOG, course, { course = it }, seed = { 99 }, onDone = {}, onBack = {}) }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Attacker rolls 1 die")
        compose.mainClock.advanceTimeBy(300)
        val place = compose.onNodeWithText("Show all").fetchSemanticsNode().boundsInRoot.center
        while (compose.onAllNodesWithText("Show all").fetchSemanticsNodes().isNotEmpty()) {
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { click(place) }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf(Side.Attacker), compose.runOnIdle { course.now.salvos.map { it.side } }, "who has rolled")
    }
}
