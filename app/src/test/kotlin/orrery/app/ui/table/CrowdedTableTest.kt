package orrery.app.ui.table

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.LARGEST_TEXT
import orrery.app.PHONE_INSET
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.SMALL_PHONE
import orrery.app.SMALL_PHONE_SIDEWAYS
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.TABLET_UPRIGHT
import orrery.app.assertInReach
import orrery.app.assertReads
import orrery.app.longNamed
import orrery.game.clock.TimerRules
import orrery.game.round.Phase
import orrery.game.score.adjustPoints
import orrery.store.TableLook
import orrery.testkit.BEN
import orrery.testkit.CLEO

/** Table view with eight long names, once round the table so that whoever has the turn sits on every side. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrowdedTableTest {
    @get:Rule
    val compose = createComposeRule()

    private val turns = longNamed {
        pick(1, 2, 3, 4, 5, 6, 7, 8)
        startActionPhase()
        act { adjustPoints(BEN, 4) }
        act { adjustPoints(CLEO, 7) }
        endTurn()
        pass()
    }

    private fun show(look: TableLook, timed: Boolean) =
        Device().start(turns, Screen.Table, TimerRules.Default.takeIf { timed }).also {
            it.chooseTable(look)
            compose.setContent { Shell(it) }
        }

    private fun roundTheTable(name: String, look: TableLook, timed: Boolean = false) {
        show(look, timed)
        repeat(7) { turn ->
            compose.assertReads("$name-$turn")
            listOf("Pass", "End turn", "Pause").forEach { compose.onNodeWithText(it).assertInReach() }
            compose.onNodeWithContentDescription("Leave table view").assertInReach()
            compose.onNodeWithText("End turn").performClick()
        }
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun flatSmallPhone() = roundTheTable("flat-small", FLAT)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun flatSmallPhoneTimed() = roundTheTable("flat-small-timed", FLAT, timed = true)

    /** Turned by hand the middle can be narrower than a name. */
    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun flatSmallPhoneTurnedByHand() {
        val app = show(FLAT, timed = true)
        repeat(4) {
            compose.assertReads("flat-small-turned-$it")
            compose.runOnIdle { app.chooseTable(app.table.copy(turn = it + 1)) }
        }
    }

    @Test
    @Config(qualifiers = PHONE_INSET, fontScale = 1.3f)
    fun flatLargeText() = roundTheTable("flat-large-text", FLAT, timed = true)

    /** Too little room to lie flat with text this large, so it stands. */
    @Test
    @Config(qualifiers = PHONE_INSET, fontScale = LARGEST_TEXT)
    fun flatLargestText() {
        roundTheTable("flat-largest-text", FLAT)
        compose.onNodeWithText("Flat").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet() = roundTheTable("flat-tablet", FLAT)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTabletTurnedByHand() {
        val app = show(FLAT, timed = false)
        repeat(4) {
            compose.assertReads("flat-tablet-turned-$it")
            compose.runOnIdle { app.chooseTable(app.table.copy(turn = it + 1)) }
        }
    }

    @Test
    @Config(qualifiers = TABLET_UPRIGHT, fontScale = 1.3f)
    fun flatTabletUpright() = roundTheTable("flat-tablet-upright", FLAT, timed = true)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun standSmallPhone() = roundTheTable("stand-small", TableLook())

    @Test
    @Config(qualifiers = PHONE_INSET, fontScale = LARGEST_TEXT)
    fun standLargestText() = roundTheTable("stand-largest-text", TableLook(), timed = true)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET, fontScale = LARGEST_TEXT)
    fun standSidewaysLargestText() = roundTheTable("stand-sideways-largest-text", TableLook())

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun standSidewaysSmallPhone() = roundTheTable("stand-sideways-small", TableLook(), timed = true)

    @Test
    @Config(qualifiers = TABLET)
    fun standTablet() = roundTheTable("stand-tablet", TableLook())

    /** The bar of a low window holds the round, the clock and the controls, and none lies over another. */
    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS)
    fun picksSidewaysSmallPhone() {
        val app = Device().start(longNamed { pick(1, 2) }, Screen.Table, TimerRules.Default)
        compose.setContent { Shell(app) }
        compose.assertReads("picks-sideways-small")
        compose.onNodeWithContentDescription("Round 1, ${Phase.Strategy} phase").assertExists()
    }
}

private val FLAT = TableLook(flat = true)
