package orrery.app.ui.setup

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.TABLET
import orrery.app.cover
import orrery.app.typeOnPhone
import orrery.app.ui.design.OrreryTheme
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.testkit.CATALOG

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View
    private var started: List<GameEvent> = emptyList()
    private var failure: String? = null
    private var lastGroup by mutableStateOf(emptyList<Seat>())
    private var lastConfig by mutableStateOf<RulesetConfig?>(null)
    private val created get() = started.filterIsInstance<GameCreated>().single()

    private val restoration = StateRestorationTester(compose)

    @Before
    fun open() = restoration.setContent {
        view = LocalView.current
        OrreryTheme { SetupScreen(CATALOG, lastGroup, ::start, {}, lastConfig = lastConfig) }
    }

    private fun start(events: List<GameEvent>): String? {
        started = events
        return failure
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun described(text: String) = compose.onNodeWithContentDescription(text).performScrollTo()

    @Test
    fun `count, target, names and colours are taken over`() {
        tap("4 players")
        tap("14 points")
        described("Name of player 1").performTextReplacement(" Ada ")
        described("Name of player 2").performTextReplacement(" ")
        described("Colour of player 1: Red").performClick()
        described("Pink").performClick()
        compose.onNodeWithText("Start").performClick()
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
        compose.onNodeWithText("Start").performClick()
        assertEquals(4, created.seats.size)
        assertEquals("Ada", created.seats[0].name)
        assertEquals(listOf(PlayerColor.Pink, PlayerColor.Green), created.seats.take(2).map { it.color })
        assertEquals(14, created.ruleset.vpTarget)
    }

    private fun pick(player: Int, faction: String) {
        described("Faction of player $player: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement(faction)
        compose.onNodeWithText("The $faction").performClick()
    }

    @Test
    fun `a faction is found by search, is optional and goes into the game`() {
        tap("3 players")
        pick(2, "Federation of Sol")
        described("Faction of player 2: The Federation of Sol").assertExists()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol"), null), created.seats.map { it.faction })
    }

    @Test
    fun `another seat is not offered a taken faction`() {
        pick(1, "Federation of Sol")
        described("Faction of player 2: none").performClick()
        compose.onNodeWithText("The Emirates of Hacan").assertExists()
        compose.onNodeWithText("The Federation of Sol").assertDoesNotExist()
        // The base game alone has no Keleres.
        compose.onNodeWithText("Keleres", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a faction can be given back`() {
        pick(1, "Federation of Sol")
        described("Faction of player 1: The Federation of Sol").performClick()
        compose.onNodeWithText("No faction").performClick()
        compose.onNodeWithText("Start").performClick()
        assertNull(created.seats.first().faction)
    }

    @Test
    fun `a faction and an open picker survive the death of the process`() {
        pick(1, "Federation of Sol")
        described("Faction of player 2: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Hacan")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Faction of Player 2").assertExists()
        compose.onNodeWithText("The Emirates of Hacan").performClick()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(FactionId("sol"), FactionId("hacan")), created.seats.take(2).map { it.faction })
    }

    @Test
    fun `the boxes are switched one by one`() {
        tap("Prophecy of Kings")
        tap("14 points")
        compose.onNodeWithText("Start").performClick()
        assertEquals(true, created.ruleset.pok)
        assertEquals(false, created.ruleset.thundersEdge)
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `a faction goes with the box that brought it`() {
        tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        tap("Prophecy of Kings")
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol")), created.seats.take(2).map { it.faction })
        assertEquals(false, created.ruleset.pok)
    }

    @Test
    fun `a faction comes back with its box, and one still allowed is never touched`() {
        tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        tap("Prophecy of Kings")
        described("Faction of player 1: none").assertExists()
        tap("Prophecy of Kings")
        described("Faction of player 1: The Argent Flight").assertExists()
        described("Faction of player 2: The Federation of Sol").assertExists()
    }

    @Test
    fun `a faction chosen while the box was away stays`() {
        tap("3 players")
        tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(3, "Empyrean")
        tap("Prophecy of Kings")
        pick(1, "Federation of Sol")
        described("Move player 3 up").performClick()
        tap("Prophecy of Kings")
        start()
        assertEquals(
            listOf(FactionId("sol"), FactionId("empyrean"), null),
            created.seats.map { it.faction },
        )
    }

    @Test
    fun `a Keleres variant is chosen by the home it takes, and rules out that faction and the other variants`() {
        tap("Prophecy of Kings")
        described("Faction of player 1: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Keleres")
        compose.onNodeWithText("The Council Keleres - Xxcha").assertExists()
        compose.onNodeWithText("The Council Keleres - Argent").assertExists()
        compose.onNodeWithText("Search").performTextReplacement("")
        compose.onNodeWithText("The Council Keleres - Mentak").performScrollTo().performClick()
        described("Faction of player 2: none").performClick()
        compose.onNodeWithText("The Mentak Coalition").assertDoesNotExist()
        compose.onNodeWithText("Keleres", substring = true).assertDoesNotExist()
    }

    private fun start() {
        compose.onNodeWithText("Start").performClick()
    }

    private fun press(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `every player without a faction is dealt a different one`() {
        pick(1, "Federation of Sol")
        press("Random factions")
        start()
        val factions = created.seats.map { it.faction }
        assertEquals(FactionId("sol"), factions.first())
        assertEquals(6, factions.filterNotNull().toSet().size)
    }

    @Test
    fun `one player draws a random faction`() {
        described("Faction of player 2: none").performClick()
        press("Random faction")
        start()
        assertEquals(listOf(false, true), created.seats.take(2).map { it.faction != null })
    }

    @Test
    fun `pick from N deals choices that survive process death, and a tap takes one`() {
        tap("3 players")
        press("Pick from 2")
        restoration.emulateSavedInstanceStateRestore()
        val dealt = CATALOG.factions.map { it.name }
            .filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(6, dealt.size)
        press(dealt.first())
        compose.onAllNodesWithText(dealt.first()).assertCountEquals(1)
        start()
        val taken = created.seats.mapNotNull { it.faction }.map { id -> CATALOG.factions.single { it.id == id }.name }
        assertEquals(listOf(dealt.first()), taken)
    }

    @Test
    fun `the first seat is speaker until another is chosen`() {
        described("Speaker: player 1").assertIsSelected()
        described("Speaker: player 3").performClick()
        restoration.emulateSavedInstanceStateRestore()
        described("Speaker: player 3").assertIsSelected()
        start()
        assertEquals(SeatId(2), created.speaker)
    }

    @Test
    fun `a random speaker is one of the players`() {
        tap("3 players")
        press("Random speaker")
        start()
        assertTrue(created.speaker.index in 0..2)
    }

    @Test
    fun `up and down change the table order, and speaker, faction and colour go along`() {
        tap("3 players")
        described("Name of player 1").performTextReplacement("Ada")
        described("Name of player 2").performTextReplacement("Ben")
        pick(1, "Federation of Sol")
        described("Speaker: player 1").performClick()
        described("Move player 1 down").performClick()
        start()
        assertEquals(listOf("Ben", "Ada", "Player 3"), created.seats.map { it.name })
        assertEquals(listOf(null, FactionId("sol"), null), created.seats.map { it.faction })
        assertEquals(PlayerColor.Red, created.seats[1].color)
        assertEquals(SeatId(1), created.speaker)
        described("Move player 2 up").performClick()
        start()
        assertEquals(listOf("Ada", "Ben", "Player 3"), created.seats.map { it.name })
    }

    @Test
    fun `dragging the handle down moves a player past the neighbours`() {
        tap("3 players")
        described("Name of player 1").performTextReplacement("Ada")
        val row = described("Move player 2 up").fetchSemanticsNode().boundsInRoot.top -
            compose.onNodeWithContentDescription("Move player 1 up").fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithContentDescription("Drag player 1").performScrollTo().performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, 2 * row / 20)) }
            up()
        }
        start()
        assertEquals(listOf("Player 2", "Player 3", "Ada"), created.seats.map { it.name })
    }

    @Test
    fun `galactic events come with Thunder's Edge and go with it`() {
        val event = CATALOG.galacticEvents.first()
        compose.onNodeWithText("Galactic events", substring = true).assertDoesNotExist()
        tap("Thunder's Edge")
        press("Galactic events: none")
        press(event.name)
        restoration.emulateSavedInstanceStateRestore()
        tap("Done")
        compose.onNodeWithText("Galactic events: 1").assertExists()
        start()
        assertEquals(setOf(event.id), created.ruleset.galacticEvents)
        press("Thunder's Edge")
        start()
        assertEquals(emptySet(), created.ruleset.galacticEvents)
    }

    @Test
    fun `seven players without Prophecy of Kings are advised, and start all the same`() {
        tap("7 players")
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertExists()
        start()
        assertEquals(7, created.seats.size)
        press("Prophecy of Kings")
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertDoesNotExist()
    }

    @Test
    fun `the group of last time takes its places again, without factions`() {
        compose.onNodeWithText("Same group as last time").assertDoesNotExist()
        lastGroup = listOf(
            Seat(SeatId(0), "Ada", PlayerColor.Pink, FactionId("sol")),
            Seat(SeatId(1), "Ben", PlayerColor.Red),
            Seat(SeatId(2), "Cleo", PlayerColor.Blue),
            Seat(SeatId(3), "Dan", PlayerColor.Green),
        )
        press("Same group as last time")
        start()
        assertEquals(listOf("Ada", "Ben", "Cleo", "Dan"), created.seats.map { it.name })
        assertEquals(lastGroup.map { it.color }, created.seats.map { it.color })
        assertEquals(listOf(null, null, null, null), created.seats.map { it.faction })
        press("8 players")
        start()
        assertEquals(8, created.seats.map { it.color }.toSet().size)
    }

    @Test
    fun `the group of last time brings its boxes, target and galactic events`() {
        val boxes = RulesetConfig(pok = true, thundersEdge = true, vpTarget = 14, galacticEvents = emptySet())
        val event = Ruleset(boxes, CATALOG).galacticEvents().first().id
        lastGroup = listOf("Ada", "Ben", "Cleo").zip(PlayerColor.entries)
            .mapIndexed { index, (name, color) -> Seat(SeatId(index), name, color) }
        lastConfig = boxes.copy(galacticEvents = setOf(event))
        press("Same group as last time")
        start()
        assertEquals(lastConfig, created.ruleset)
    }

    @Test
    fun `a group whose options are not known leaves the boxes and the target as they are`() {
        lastGroup = listOf("Ada", "Ben", "Cleo").zip(PlayerColor.entries)
            .mapIndexed { index, (name, color) -> Seat(SeatId(index), name, color) }
        tap("14 points")
        press("Prophecy of Kings")
        press("Same group as last time")
        start()
        assertEquals(listOf("Ada", "Ben", "Cleo"), created.seats.map { it.name })
        val chosen = RulesetConfig(pok = true, thundersEdge = false, vpTarget = 14, galacticEvents = emptySet())
        assertEquals(chosen, created.ruleset)
    }

    @Test
    fun `a chosen faction has its checklist before the game`() {
        compose.onNodeWithText("Checklist").assertDoesNotExist()
        pick(1, "Federation of Sol")
        described("Setup checklist of player 1").performClick()
        compose.onNodeWithText("Jord").assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Jord").assertDoesNotExist()
    }

    @Test
    fun `start and why the game did not start stay in sight at the last player on a phone`() = startAtTheLastPlayer()

    @Test
    @Config(qualifiers = TABLET)
    fun `start and why the game did not start stay in sight at the last player on a tablet`() = startAtTheLastPlayer()

    private fun startAtTheLastPlayer() {
        failure = "The game was not saved."
        tap("7 players")
        described("Drag player 7").assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed().performClick()
        compose.onNodeWithText("The game was not saved.").assertIsDisplayed()
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertIsDisplayed()
        described("Drag player 7").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `the field typed in stays in sight above the keyboard`() {
        val hidden = (1..6).filter { player ->
            described("Name of player $player").performClick()
            compose.runOnIdle { view.typeOnPhone() }
            val inSight = compose.onNodeWithContentDescription("Name of player $player").isDisplayed()
            compose.onNodeWithText("Start").assertIsDisplayed()
            compose.runOnIdle { view.cover() }
            !inSight
        }
        assertEquals(emptyList<Int>(), hidden)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `the checklist stands beside the longest faction name`() {
        pick(1, "Universities of Jol-Nar")
        val faction = described("Faction of player 1: The Universities of Jol-Nar").fetchSemanticsNode().boundsInRoot
        val checklist = described("Setup checklist of player 1").fetchSemanticsNode().boundsInRoot
        assertTrue(checklist.top < faction.bottom && checklist.left >= faction.right, "$faction $checklist")
    }

    @Test
    fun `a game that did not start says why and keeps what was entered`() {
        failure = "The game was not saved."
        tap("4 players")
        described("Name of player 1").performTextReplacement("Ada")
        compose.onNodeWithText("Start").performClick()
        compose.onNodeWithText("The game was not saved.").assertExists()
        compose.onNodeWithText("Ada").assertExists()
        assertEquals(4, created.seats.size)
    }
}
