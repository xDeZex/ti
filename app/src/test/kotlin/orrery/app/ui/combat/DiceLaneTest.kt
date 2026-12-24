package orrery.app.ui.combat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType
import orrery.combat.RolledDie
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.testkit.CATALOG

internal fun ship(type: UnitType): UnitProfile = CATALOG.units.first { it.type == type && it.factionId == null }

internal fun salvo(vararg dice: RolledDie) = Salvo(round = 1, side = Side.Attacker, dice = dice.toList())

/** What a salvo's dice were before the roll. */
internal fun Salvo.unrolled(): List<Pair<UnitProfile, Int>> = dice.map { it.card to it.needs }

/** A lane whose [salvo] comes and goes as the test says. */
internal class LaneOnTable(first: Salvo?) {
    var salvo by mutableStateOf(first)
    var animated by mutableStateOf(true)
    var waiting by mutableStateOf(first?.unrolled().orEmpty())
    var shaken by mutableStateOf(false)
    var shown by mutableStateOf(true)
    var again by mutableStateOf(emptySet<Int>())
    var plays by mutableStateOf(0)
    lateinit var tumble: Tumble
        private set
    var ticks = 0
        private set

    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            ticks++
        }
    }

    fun showIn(compose: ComposeContentTestRule) = compose.setContent {
        CompositionLocalProvider(LocalHapticFeedback provides haptics) {
            StillTheme {
                if (shown) {
                    tumble = rememberTumble(salvo, animated, again, plays)
                    DiceLane(waiting, salvo, tumble, shaken)
                }
            }
        }
    }

    fun roll(next: Salvo) {
        waiting = next.unrolled()
        salvo = next
    }
}

private val Rolled = salvo(
    RolledDie(ship(UnitType.Cruiser), face = 7, needs = 7),
    RolledDie(ship(UnitType.Cruiser), face = 3, needs = 7, rerolled = 2),
    RolledDie(ship(UnitType.Fighter), face = 10, needs = 9),
)
private const val SAID = "Cruiser: 7, 3 rerolled from 2. Fighter: 10. 2 hits"

/** Lets [change] take effect with the clock standing still, but for the two frames it takes to show. */
internal fun ComposeContentTestRule.showing(change: () -> Unit) {
    runOnIdle {
        change()
        Snapshot.sendApplyNotifications()
    }
    repeat(2) { mainClock.advanceTimeByFrame() }
}

private fun ComposeContentTestRule.said(): String =
    onRoot().fetchSemanticsNode().children.single().config[SemanticsProperties.ContentDescription].single()

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DiceLaneTest {
    @get:Rule
    val compose = createComposeRule()

    private val lane = LaneOnTable(null)

    private fun throwDice() {
        lane.showIn(compose)
        compose.mainClock.autoAdvance = false
        compose.showing { lane.roll(Rolled) }
    }

    private val whole = DieRoll(Rolled.dice.size).duration.toLong()

    @Test
    fun `the dice that wait say what they need`() {
        lane.waiting = Rolled.unrolled() + (ship(UnitType.WarSun) to 1) + (ship(UnitType.Carrier) to 11)
        lane.showIn(compose)
        assertEquals("To roll: 2 Cruiser 7+, 1 Fighter 9+, 1 War sun always, 1 Carrier never", compose.said())
        assertTrue(lane.tumble.settled)
    }

    @Test
    fun `nothing tells the result before the last die lies, and then it is read out`() {
        throwDice()
        val end = compose.mainClock.currentTime + whole
        while (compose.mainClock.currentTime < end - 100) {
            assertEquals("Rolling", compose.said())
            assertFalse(lane.tumble.settled)
            compose.mainClock.advanceTimeBy(50)
        }
        compose.mainClock.advanceTimeBy(300)
        assertTrue(lane.tumble.settled)
        val node = compose.onNodeWithContentDescription(SAID).fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun `every landing is felt`() {
        throwDice()
        compose.mainClock.advanceTimeBy(900)
        assertEquals(0, lane.ticks)
        compose.mainClock.advanceTimeBy(whole)
        assertEquals(3, lane.ticks)
    }

    @Test
    fun `finish lets every die lie at once, and no more is felt`() {
        throwDice()
        compose.mainClock.advanceTimeBy(500)
        compose.showing { lane.tumble.finish() }
        assertTrue(lane.tumble.settled)
        assertEquals(SAID, compose.said())
        compose.mainClock.advanceTimeBy(whole)
        assertEquals(0, lane.ticks)
    }

    @Test
    fun `a salvo that was there already lies still, also on coming back in the middle of a roll`() {
        throwDice()
        compose.mainClock.advanceTimeBy(500)
        assertEquals("Rolling", compose.said())
        compose.showing { lane.shown = false }
        compose.showing { lane.shown = true }
        assertEquals(SAID, compose.said())
        assertEquals(0, lane.ticks)
    }

    @Test
    fun `the same salvo rolls again once it was taken back`() {
        throwDice()
        compose.mainClock.advanceTimeBy(whole + 100)
        assertEquals(SAID, compose.said())
        compose.showing { lane.salvo = null }
        compose.showing { lane.salvo = Rolled }
        assertEquals("Rolling", compose.said())
    }

    @Test
    fun `of a salvo that changed only the dice rolled again tumble, and the others count at once`() {
        throwDice()
        compose.mainClock.advanceTimeBy(whole + 100)
        val ticks = lane.ticks
        compose.showing {
            lane.again = setOf(1)
            lane.plays = 1
            lane.salvo =
                Rolled.copy(
                    dice = Rolled.dice.mapIndexed { at, die ->
                        if (at ==
                            1
                        ) {
                            die.copy(face = 9, rerolled = 3)
                        } else {
                            die
                        }
                    },
                )
        }
        assertEquals("Rolling", compose.said())
        compose.onNodeWithText("2 hits", useUnmergedTree = true).assertExists()
        compose.mainClock.advanceTimeBy(1_300)
        assertEquals("Cruiser: 7, 9 rerolled from 3. Fighter: 10. 3 hits", compose.said())
        assertEquals(1, lane.ticks - ticks)
    }

    @Test
    fun `dice that change without being rolled lie still`() {
        throwDice()
        compose.mainClock.advanceTimeBy(whole + 100)
        compose.showing { lane.salvo = Rolled.copy(dice = Rolled.dice.map { it.copy(needs = it.needs - 1) }) }
        assertTrue(lane.tumble.settled)
        assertEquals(SAID, compose.said())
    }

    @Test
    fun `without animation a new salvo lies at once`() {
        lane.animated = false
        throwDice()
        assertEquals(SAID, compose.said())
        assertEquals(0, lane.ticks)
    }
}

/** With the system's animations off. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DiceLaneWithoutMotionTest {
    @get:Rule
    val compose = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    /** That the system had animations off once left the dice still, which was taken for a fault. */
    @Test
    fun `the dice tumble all the same, for as long as ever`() {
        val lane = LaneOnTable(null)
        lane.showIn(compose)
        compose.mainClock.autoAdvance = false
        compose.showing { lane.roll(Rolled) }
        val whole = DieRoll(Rolled.dice.size).duration.toLong()
        val times = List(3) {
            compose.mainClock.advanceTimeBy(whole / 4)
            assertEquals("Rolling", compose.said())
            lane.tumble.time(Rolled)
        }
        times.forEachIndexed { at, time -> assertEquals(whole / 4f * (at + 1), time, 50f) }
        compose.mainClock.advanceTimeBy(whole / 4 + 100)
        assertEquals(SAID, compose.said())
        assertEquals(3, lane.ticks)
    }

    @Test
    fun `the dice that are shaken tremble`() {
        lateinit var phase: State<Float>
        compose.mainClock.autoAdvance = false
        compose.setContent { phase = rememberTremble() }
        val phases = List(5) {
            compose.mainClock.advanceTimeBy(130)
            phase.value
        }
        assertEquals(phases.distinct(), phases)
    }
}

/** When the dice come down, and what they show until then. */
class DiceLaneTimesTest {
    @Test
    fun `one die takes a good second and many at most four`() {
        assertEquals(0, DieRoll(0).duration)
        assertEquals(1200, DieRoll(1).duration)
        assertEquals(4000, DieRoll(24).duration)
        (1..40).zipWithNext { few, more -> assertTrue(DieRoll(few).duration <= DieRoll(more).duration) }
    }

    @Test
    fun `they land one by one, slower towards the last, and all before the end`() {
        for (count in 2..40) {
            val roll = DieRoll(count)
            val gaps = (0 until count).map(roll::lands).zipWithNext { one, next -> next - one }
            assertTrue(gaps.all { it > 0 }, "$count dice: $gaps")
            assertTrue(gaps.zipWithNext().all { (one, next) -> next > one - 0.01f }, "$count dice: $gaps")
            assertTrue(roll.lands(count - 1) < roll.duration, "$count dice")
            assertEquals(count, roll.landed(roll.duration.toFloat()))
            assertEquals(0, roll.landed(roll.lands(0) - 1))
        }
    }

    @Test
    fun `a die shows its face when it lands and never before`() {
        val roll = DieRoll(12)
        for (index in 0 until 12) {
            for (face in 1..10) {
                assertNull(roll.pose(index, face, 0f).face)
                val before = generateSequence(1f) { it + 7 }.takeWhile { it < roll.lands(index) }
                    .map { roll.pose(index, face, it) }.toList()
                assertTrue(before.none { it.landed || it.face == face || it.face !in 1..10 })
                assertTrue(before.map { it.face }.distinct().size > 5)
                val after = roll.pose(index, face, roll.lands(index))
                assertEquals(face, after.face)
                assertTrue(after.landed)
            }
        }
    }

    @Test
    fun `it comes down upright and comes to rest flat on the table`() {
        val roll = DieRoll(5)
        val last = roll.pose(4, 8, roll.lands(4) - 0.01f)
        assertEquals(0f, (last.turn + 180).mod(360f) - 180, 1f)
        assertEquals(0f, last.lift, 0.01f)
        val rest = roll.pose(4, 8, Float.POSITIVE_INFINITY)
        assertEquals(0f, rest.lift, 0.001f)
        assertEquals(DiePose(face = 8, landed = true, lift = rest.lift), rest)
    }

    @Test
    fun `waiting dice tremble each on its own, without a jump when the time starts over`() {
        assertNotEquals(tremble(0, 0.3f), tremble(1, 0.3f))
        for (index in 0..20) {
            assertEquals(tremble(index, 0f).turn, tremble(index, 1f).turn, 0.01f)
            assertEquals(tremble(index, 0f).lift, tremble(index, 1f).lift, 0.001f)
        }
    }
}
