package orrery.app.ui.design

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.TABLET
import orrery.app.against
import orrery.app.cover
import orrery.app.tapAsShown
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Advice

/** A few frames: a state is seen in one, its effect runs in the next. Far less than a handover. */
private const val FRAMES = 64L

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class DesignTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent { OrreryTheme { Window(content) } }

    private fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInRoot

    @Test
    fun `the stepper moves by one and stops at the ends of its range`() {
        var value by mutableIntStateOf(1)
        show { Stepper("Fleet", value, { value = it }, 0..2) }
        val plus = compose.onNodeWithContentDescription("Fleet plus 1")
        val minus = compose.onNodeWithContentDescription("Fleet minus 1")
        plus.performClick()
        assertEquals(2, value)
        plus.assertIsNotEnabled()
        minus.performClick()
        minus.performClick()
        assertEquals(0, value)
        minus.assertIsNotEnabled()
        plus.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the keys grow on a tablet`() {
        show { Stepper("Fleet", 1, {}, 0..2) }
        compose.onNodeWithContentDescription("Fleet plus 1").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp)
    }

    /** Upright and turned a quarter, as the middle of the table view nests it. */
    private fun expandedWays(): List<Boolean> {
        val ways = mutableMapOf<Int, Boolean>()
        show {
            Box(Modifier.fillMaxSize()) {
                for (turns in 0..1) {
                    Rotated(turns, Modifier.matchParentSize()) {
                        Window {
                            ways[turns] =
                                LocalExpanded.current
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return ways.toSortedMap().values.toList()
    }

    @Test
    fun `an upright phone is compact, also what is turned in it`() = assertEquals(listOf(false, false), expandedWays())

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side is wide but too low for two panes`() = assertEquals(listOf(false, false), expandedWays())

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet is expanded, but not what is turned in it`() = assertEquals(listOf(true, false), expandedWays())

    @Test
    fun `the number pad types, deletes and clears`() {
        var value by mutableIntStateOf(0)
        show { NumberPad(value, { value = it }) }
        compose.tapAsShown("4")
        compose.tapAsShown("0")
        compose.tapAsShown("7")
        assertEquals(407, value)
        compose.onNodeWithContentDescription("Entered 407").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete").performClick()
        assertEquals(40, value)
        compose.tapAsShown("9")
        compose.tapAsShown("9")
        compose.tapAsShown("9")
        assertEquals(4099, value)
        compose.tapAsShown("Clear")
        assertEquals(0, value)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `an undo label takes the width while there is nothing to redo`() {
        var redo by mutableStateOf<String?>(null)
        val undo = "Ben played Politics as a secondary"
        show { UndoBar(undo, redo, {}, {}) }
        val alone = compose.onNodeWithText("Undo: $undo").bounds().width
        val room = compose.onRoot().bounds().width
        assertTrue(alone > room / 2, "$alone of $room")
        redo = "Anna ended the action phase"
        compose.waitForIdle()
        // Neither fits in its half: the middle is left out on the screen, and TalkBack says it all.
        assertTrue(compose.onNodeWithContentDescription("Undo: $undo").bounds().width <= room / 2)
        val cut = compose.onNode(hasText("Undo: ", substring = true)).assertIsDisplayed()
        cut.assertTextContains("as a secondary", substring = true)
    }

    @Test
    fun `a page scrolls between the system bars, not under them`() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            OrreryTheme { Page { repeat(60) { SecondaryButton("Row $it", {}) } } }
        }
        compose.runOnIdle { view.cover(top = 100, bottom = 80) }
        val height = compose.onRoot().bounds().height
        for (row in listOf(30, 59, 0)) {
            compose.onNodeWithText("Row $row").performScrollTo()
            val seen = compose.onAllNodesWithText("Row", substring = true).fetchSemanticsNodes()
                .map { it.boundsInRoot }.filter { it.height > 0 }
            assertTrue(seen.minOf { it.top } >= 100 && seen.maxOf { it.bottom } <= height - 80, "$row: $seen")
        }
    }

    @Test
    fun `advice gives its reasons and both ways out`() {
        val taps = mutableListOf<String>()
        val advice = listOf(Advice("a", "Ben has passed."), Advice("b", "It is not the action phase."))
        show { AdviceSheet(advice, { taps += "anyway" }, { taps += "cancel" }) }
        advice.forEach { compose.onNodeWithText(it.text).assertIsDisplayed() }
        compose.tapAsShown("Anyway")
        compose.tapAsShown("Cancel")
        assertEquals(listOf("anyway", "cancel"), taps)
    }

    @Test
    fun `touch turns with what is rotated`() {
        var turns by mutableIntStateOf(0)
        var tapped by mutableStateOf("")
        show {
            Rotated(turns, Modifier.testTag("turned")) {
                Row {
                    SecondaryButton("First", { tapped = "First" })
                    SecondaryButton("Second", { tapped = "Second" })
                }
            }
        }
        val room = compose.onNodeWithTag("turned")
        val upright = room.bounds()
        for (turn in 0..3) {
            turns = turn
            compose.waitForIdle()
            val first = compose.onNodeWithText("First").bounds().center
            val second = compose.onNodeWithText("Second").bounds().center
            when (turn) {
                0 -> assertTrue(first.x < second.x)
                1 -> assertTrue(first.y < second.y)
                2 -> assertTrue(first.x > second.x)
                else -> assertTrue(first.y > second.y)
            }
            val bounds = room.bounds()
            assertEquals(if (turn % 2 == 0) upright.width else upright.height, bounds.width, "turn $turn")
            for (name in listOf("Second", "First")) {
                compose.tapAsShown(name)
                assertEquals(name, tapped, "turn $turn")
            }
        }
    }

    @Test
    fun `the ring says whose turn it is`() {
        val seats = listOf(Seat(SeatId(0), "Anna", PlayerColor.Red), Seat(SeatId(1), "Ben", PlayerColor.Black))
        show { InitiativeRing(seats, SeatId(1), SeatId(0), emptySet()) }
        compose.onNodeWithContentDescription("Ben's turn, then Anna").assertIsDisplayed()
    }

    /** What [judge] finds wrong with either theme. */
    private fun faults(judge: ColorScheme.(day: Boolean) -> List<String>): List<String> {
        val found = mutableListOf<String>()
        compose.setContent {
            for (day in listOf(false, true)) OrreryTheme(day) { found += MaterialTheme.colorScheme.judge(day) }
        }
        compose.waitForIdle()
        return found
    }

    private val ColorScheme.grounds
        get() = listOf(
            background,
            surfaceContainerLow,
            surfaceContainer,
            surfaceContainerHigh,
            surfaceContainerHighest,
        )

    @Test
    fun `every player's mark stands out 3 to 1 on every ground, by night and by day`() = assertEquals(
        emptyList(),
        faults { day ->
            PlayerColor.entries.map { it to grounds.minOf { ground -> it.shade(day).against(ground) } }
                .filter { it.second < 3 }
                .map { "${it.first}, day $day: ${it.second}" }
        },
    )

    @Test
    fun `text reads 4,5 to 1 on every ground, also that of a player who has passed`() = assertEquals(
        emptyList(),
        faults { day ->
            grounds.flatMap { ground ->
                listOf(onSurface, dim, onSecondaryContainer)
                    .map { it.compositeOver(ground).against(ground) }
                    .filter { it < 4.5f }
                    .map { "day $day on $ground: $it" }
            }
        },
    )

    @Test
    fun `the mark of a player who has passed still stands out where its row can be`() = assertEquals(
        emptyList(),
        faults { day ->
            listOf(surfaceContainerLow, surfaceContainer).flatMap { ground ->
                PlayerColor.entries
                    .map { it to it.shade(day).copy(alpha = DIM).compositeOver(ground).against(ground) }
                    .filter { it.second < 3 }
                    .map { "${it.first}, day $day: ${it.second}" }
            }
        },
    )

    private val brass = SemanticsMatcher.keyIsDefined(Brass)

    @Test
    fun `a primary button counts as brass only while it can be used`() {
        var enabled by mutableStateOf(true)
        show {
            Column {
                PrimaryButton("Cast", {}, enabled = enabled)
                SecondaryButton("Abstain", {})
            }
        }
        compose.onNode(brass).assertTextEquals("Cast")
        enabled = false
        compose.onAllNodes(brass).assertCountEquals(0)
        compose.onNodeWithText("Cast").assertIsNotEnabled()
    }

    /** A turn that moves on by its own button, as on Now. */
    @Composable
    private fun Turn(turn: Int, onEnd: () -> Unit) {
        val handover = rememberHandover(turn)
        ActionPane(dock = { Acts(null) { PrimaryButton("End turn", onEnd) } }, busy = rememberGuard(turn)) {
            handover.content { Text("Player $it") }
        }
    }

    @Test
    fun `a double tap in the dock acts for one player only`() {
        var turn by mutableIntStateOf(1)
        show { Turn(turn) { turn++ } }
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("End turn")
        compose.mainClock.advanceTimeBy(FRAMES)
        assertEquals(2, turn)
        compose.tapAsShown("End turn")
        compose.mainClock.advanceTimeBy(HANDOVER_MILLIS * 2L)
        compose.tapAsShown("End turn")
        assertEquals(2, turn)
        compose.mainClock.advanceTimeBy(GUARD_MILLIS - HANDOVER_MILLIS * 2L + FRAMES)
        compose.tapAsShown("End turn")
        assertEquals(3, turn)
    }

    @Test
    fun `undo waits after another device's act, and not after one's own`() {
        var act by mutableIntStateOf(9)
        var theirs by mutableStateOf(true)
        show { UndoBar("act $act", null, { act-- }, {}, theirs = theirs) }
        compose.mainClock.autoAdvance = false
        act = 8
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(THEIRS_MILLIS * 3L / 5)
        compose.tapAsShown("Undo: act 8")
        assertEquals(8, act)
        compose.mainClock.advanceTimeBy(THEIRS_MILLIS / 2L)
        theirs = false
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(FRAMES)
        compose.tapAsShown("Undo: act 8")
        compose.mainClock.advanceTimeBy(FRAMES)
        compose.tapAsShown("Undo: act 7")
        assertEquals(6, act)
    }

    @Test
    fun `during a handover only the new name is there to be read out`() {
        var turn by mutableIntStateOf(1)
        show { Turn(turn) {} }
        compose.mainClock.autoAdvance = false
        turn = 2
        Snapshot.sendApplyNotifications() // No frame of its own does that while the clock stands.
        compose.mainClock.advanceTimeBy(FRAMES)
        compose.onNodeWithText("Player 2").assertExists()
        compose.onNodeWithText("Player 1").assertDoesNotExist()
    }

    @Test
    fun `the first name stands without a handover`() {
        val moving = mutableListOf<Boolean>()
        compose.mainClock.autoAdvance = false
        show { moving += rememberHandover("Anna").moving }
        compose.mainClock.advanceTimeBy(HANDOVER_MILLIS + FRAMES)
        assertEquals(setOf(false), moving.toSet())
    }

    @Test
    fun `without a dock and a hint there is only the content`() {
        var hint by mutableStateOf<String?>(null)
        show { ActionPane(dock = null, hint = hint) { Box(Modifier.fillMaxWidth().height(2000.dp).testTag("all")) } }
        val room = compose.onRoot().bounds().height
        assertEquals(room, compose.onNodeWithTag("all").bounds().bottom)
        hint = "Dan picks a strategy card"
        compose.onNodeWithText("Dan picks a strategy card").assertIsDisplayed()
        assertTrue(compose.onNodeWithTag("all").bounds().bottom < room)
    }

    /** The tops of the [cards] tiles and of the button in a dock, in that order. */
    private fun dockTops(cards: Int): List<Float> {
        show {
            ActionPane(
                dock = {
                    Tiles { repeat(cards) { ChoiceTile("Card $it", {}) } }
                    Acts({ SecondaryButton("Pass", {}) }) { PrimaryButton("End turn", {}) }
                },
            ) {}
        }
        val tiles = List(cards) { compose.onNodeWithText("Card $it").bounds().center.y }
        return tiles + compose.onNodeWithText("End turn").bounds().center.y
    }

    @Test
    fun `two cards to play stand side by side above the button`() {
        val (first, second, button) = dockTops(cards = 2)
        assertEquals(first, second)
        assertTrue(second < button)
    }

    @Test
    fun `four cards to play take two lines on a phone`() {
        val tops = dockTops(cards = 4)
        assertEquals(tops[0], tops[1])
        assertEquals(tops[2], tops[3])
        assertTrue(tops[1] < tops[2] && tops[3] < tops[4], "$tops")
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side has the whole dock on one line`() {
        val tops = dockTops(cards = 2)
        assertTrue(tops.max() - tops.min() < 2, "$tops")
    }

    @Test
    fun `Pass is to the left of a wider End turn`() {
        dockTops(cards = 0)
        val pass = compose.onNodeWithText("Pass").bounds()
        val end = compose.onNodeWithText("End turn").bounds()
        assertTrue(pass.right <= end.left && pass.width * 2 < end.width, "$pass $end")
    }

    private val phases = listOf("Strategy", "Action", "Status", "Agenda")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `the stage bar says one thing, and keeps to its room with a large font`() {
        var scale by mutableFloatStateOf(1f)
        show {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale)) { StageBar(2, phases, 1, "Paused") }
        }
        val bar = compose.onNodeWithContentDescription("Round 2, Action phase")
        for (font in listOf(1f, 2f)) {
            scale = font
            bar.assertIsDisplayed()
            compose.onNodeWithText("Paused").assertIsDisplayed()
            assertTrue(bar.bounds().right < compose.onNodeWithText("Paused").bounds().left, "font $font")
        }
        compose.onNodeWithText("Strategy").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `where even the dots leave no room the stage bar goes without its note`() {
        var width by mutableStateOf(320.dp)
        show { Box(Modifier.width(width)) { StageBar(2, phases, 1, "Action 8 min") } }
        compose.onNodeWithText("Action 8 min").assertIsDisplayed()
        width = 200.dp
        compose.onNodeWithText("Action 8 min").assertDoesNotExist()
        compose.onNodeWithContentDescription("Round 2, Action phase").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `with a large font the stage bar writes the current phase alone`() {
        var scale by mutableFloatStateOf(1f)
        show {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale)) { StageBar(2, phases, 1) }
        }
        val bar = compose.onNodeWithContentDescription("Round 2, Action phase")
        val usual = bar.bounds().width
        scale = 2f
        compose.waitForIdle()
        // All four words would be twice as wide, or cut off at the edge.
        assertTrue(bar.bounds().width < usual, "${bar.bounds().width}, was $usual")
    }

    @Test
    fun `the acts of a bar are in one menu on a phone`() {
        var opened = ""
        val acts = listOf("Table view", "Rules").map { MenuAct(it, OrreryIcons.Table) { opened = it } }
        show { StageBar(2, phases, 1, actions = acts) }
        compose.onNodeWithText("Rules").assertDoesNotExist()
        compose.onNodeWithContentDescription("More").performClick()
        compose.tapAsShown("Rules")
        assertEquals("Rules", opened)
        compose.onNodeWithText("Rules").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the acts of a bar stand in it on a tablet`() {
        var opened = ""
        show { TopBar("Laws", {}, actions = listOf(MenuAct("Rules", OrreryIcons.Rules) { opened = "Rules" })) }
        compose.tapAsShown("Rules")
        assertEquals("Rules", opened)
    }

    @Test
    @Config(qualifiers = TABLET)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `where the words of its acts leave the stage no room they are in the menu, on a tablet too`() {
        var width by mutableStateOf(1000.dp)
        val names = listOf("Table view", "Combat", "Rules", "Timeline", "Pause", "All games")
        val acts = names.map { MenuAct(it, OrreryIcons.Table) {} }
        show { Box(Modifier.width(width)) { StageBar(2, phases, 1, "Paused", acts) } }
        val bar = compose.onNodeWithContentDescription("Round 2, Action phase")
        assertTrue(bar.bounds().right < compose.onNodeWithText("Paused").bounds().left)
        assertTrue(
            compose.onNodeWithText("Paused").bounds().right <= compose.onNodeWithText("Table view").bounds().left,
        )
        width = 730.dp
        compose.onNodeWithText("Table view").assertDoesNotExist()
        compose.onNodeWithContentDescription("More").assertIsDisplayed()
        compose.onNodeWithText("Paused").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a long name is whole on two lines, with its words unbroken`() {
        val name = "Maximiliana Featherstone"
        val seat = Seat(SeatId(0), name, PlayerColor.Red)
        show { StageHead(seat, "The Federation of Sol", "Next: Ben") { Box(Modifier.size(96.dp)) } }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText(name).fetchSemanticsNode()
        text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        assertFalse(layout.hasVisualOverflow)
        val lines = List(layout.lineCount) { name.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim() }
        assertEquals(listOf("Maximiliana", "Featherstone"), lines)
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
    }

    @Test
    fun `a switch row is switched anywhere on it`() {
        var on by mutableStateOf(false)
        show { Section("Game") { SwitchRow("Thunder's Edge", on, { on = it }) } }
        val row = compose.onNodeWithText("Thunder's Edge")
        row.assertIsOff().performClick()
        row.assertIsOn()
    }

    private val anna = Seat(SeatId(0), "Anna", PlayerColor.Red)
    private val ben = Seat(SeatId(1), "Ben", PlayerColor.Blue)

    @Test
    fun `seat chips tell who is chosen, and one that is out cannot be`() {
        var chosen by mutableStateOf(emptySet<SeatId>())
        show {
            SeatChips(
                listOf(anna, ben),
                { chosen = chosen + it.id },
                chosen = chosen,
                enabled = { it != ben },
                hint = { "3/4" },
                description = { "${it.name}: Corner the Market" },
            )
        }
        compose.onNodeWithContentDescription("Ben: Corner the Market").assertIsNotEnabled().performClick()
        val chip = compose.onNodeWithContentDescription("Anna: Corner the Market")
        chip.assertIsNotSelected().performClick()
        chip.assertIsSelected()
        assertEquals(setOf(anna.id), chosen)
    }

    @Test
    fun `segments have one answer or none yet, and keep their places`() {
        var answer by mutableStateOf<Boolean?>(null)
        show { Segments(listOf(true, false), answer, { if (it) "Done" else "Skip" }, { answer = it }) }
        val before = compose.onNodeWithText("Skip").assertIsNotSelected().bounds()
        compose.onNodeWithText("Done").assertIsNotSelected()
        compose.tapAsShown("Skip")
        assertEquals(false, answer)
        compose.onNodeWithText("Skip").assertIsSelected()
        compose.onNodeWithText("Done").assertIsNotSelected()
        assertEquals(before, compose.onNodeWithText("Skip").bounds())
    }

    @Test
    fun `segments at the end of a row leave the name its room`() {
        show {
            Section("Who follows?") {
                SeatRow(ben, SeatState.Waiting, trailing = { Segments(listOf("Done", "Skip"), null, { it }, {}) })
            }
        }
        compose.onNodeWithText("Ben").assertIsDisplayed()
        assertTrue(compose.onNodeWithText("Ben").bounds().right <= compose.onNodeWithText("Done").bounds().left)
    }

    @Test
    fun `a seat row says how it stands and whose points it has`() {
        var opened = false
        show {
            Section("Turn order") {
                SeatRow(anna, SeatState.Next, support = "8 Imperial", points = 3, pointsDescription = true)
                SeatRow(ben, SeatState.Out, onClick = { opened = true })
            }
        }
        compose.onNodeWithText("Next · 8 Imperial").assertIsDisplayed()
        compose.onNodeWithContentDescription("Anna has 3").assertIsDisplayed()
        compose.onNodeWithText("Eliminated").performClick()
        assertTrue(opened)
    }

    @Test
    fun `the menu of a row does not open the row`() {
        val taps = mutableListOf<String>()
        show {
            Section("Laws") {
                ListRow(
                    "Minister of War",
                    { taps += "row" },
                    trailing = { RowMenu("Minister of War", listOf(MenuAct("Remove") { taps += "remove" })) },
                )
            }
        }
        compose.onNodeWithContentDescription("More: Minister of War").performClick()
        compose.tapAsShown("Remove")
        compose.tapAsShown("Minister of War")
        assertEquals(listOf("remove", "row"), taps)
    }

    @Test
    fun `a tap beside the advice cancels, one on it does not`() {
        var cancelled = 0
        show { AdviceSheet(listOf(Advice("a", "Ben has passed.")), {}, { cancelled++ }) }
        compose.tapAsShown("Ben has passed.")
        assertEquals(0, cancelled)
        compose.onRoot().performTouchInput { click(Offset(20f, 20f)) }
        assertEquals(1, cancelled)
    }
}

/** With the system's animations off. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class StillDesignTest {
    @get:Rule
    val compose = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor = 0f
        },
    )

    @Test
    fun `a handover is over in the next frame`() {
        var turn by mutableIntStateOf(1)
        var moving = false
        compose.setContent {
            OrreryTheme {
                val handover = rememberHandover(turn)
                moving = handover.moving
                handover.content { Text("Player $it") }
            }
        }
        compose.mainClock.autoAdvance = false
        turn = 2
        Snapshot.sendApplyNotifications() // No frame of its own does that while the clock stands.
        compose.mainClock.advanceTimeBy(FRAMES)
        compose.onNodeWithText("Player 2").assertExists()
        assertFalse(moving)
    }
}
