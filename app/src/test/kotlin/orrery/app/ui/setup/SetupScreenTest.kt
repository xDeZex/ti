package orrery.app.ui.setup

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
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
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import kotlin.random.Random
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
import orrery.app.assertWhole
import orrery.app.cover
import orrery.app.described
import orrery.app.fromMore
import orrery.app.openSeat
import orrery.app.seatRow
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.typeOnPhone
import orrery.app.ui.design.OrreryTheme
import orrery.catalog.Box
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.setup.defaultSeats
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

    private fun open(number: Int, name: String = "Player $number") = compose.openSeat(number, name)

    private fun draw(lots: String) {
        compose.tap("Draw lots")
        compose.tapAsShown(lots)
    }

    @Test
    fun `count, target, names and colours are taken over`() {
        compose.tapDescribed("4 players")
        compose.tapDescribed("14 points")
        open(1)
        compose.described("Name of player 1").performTextReplacement(" Ada ")
        compose.described("Pink").performClick()
        open(2)
        compose.described("Name of player 2").performTextReplacement(" ")
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf("Ada", "Player 2", "Player 3", "Player 4"), created.seats.map { it.name })
        assertEquals(PlayerColor.Pink, created.seats.first().color)
        assertEquals(14, created.ruleset.vpTarget)
    }

    private fun typed(number: Int) =
        compose.described("Name of player $number").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun `a seat without a name has an empty field, also after it moved, and a typed one is kept`() {
        compose.tapDescribed("3 players")
        open(1)
        assertEquals("", typed(1))
        compose.described("Name of player 1").performImeAction()
        assertEquals("", typed(2))
        compose.described("Name of player 2").performTextReplacement("Ben")
        compose.described("Move player 2 up").performClick()
        assertEquals("Ben", typed(1))
        open(2)
        assertEquals("", typed(2))
        start()
        assertEquals(listOf("Ben", "Player 2", "Player 3"), created.seats.map { it.name })
    }

    @Test
    fun `a form an older version kept has its default names emptied`() {
        val older = SetupDraft(seats = defaultSeats(8)).renamed(SeatId(1), "Ben")
        assertEquals(SetupDraft().renamed(SeatId(1), "Ben"), SetupDraft.read(older.write(), CATALOG))
    }

    @Test
    fun `what was entered survives the death of the process`() {
        compose.tapDescribed("4 players")
        compose.tapDescribed("14 points")
        open(1)
        compose.described("Name of player 1").performTextReplacement("Ada")
        compose.described("Pink").performClick()
        open(2)
        restoration.emulateSavedInstanceStateRestore()
        compose.described("Green").performClick()
        compose.onNodeWithText("Start").performClick()
        assertEquals(4, created.seats.size)
        assertEquals("Ada", created.seats[0].name)
        assertEquals(listOf(PlayerColor.Pink, PlayerColor.Green), created.seats.take(2).map { it.color })
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `the form put aside by starting over is offered back after the death of the process`() {
        open(1)
        compose.described("Name of player 1").performTextReplacement("Ada")
        compose.fromMore("Start over")
        restoration.emulateSavedInstanceStateRestore()
        compose.fromMore("Undo start over")
        compose.onNodeWithText("Start").performClick()
        assertEquals("Ada", created.seats.first().name)
    }

    private fun pick(player: Int, faction: String) {
        open(player)
        compose.described("Faction of player $player: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement(faction)
        compose.onNodeWithText("The $faction").performClick()
    }

    @Test
    fun `a faction is found by search, is optional and goes into the game`() {
        compose.tapDescribed("3 players")
        pick(2, "Federation of Sol")
        compose.described("Faction of player 2: The Federation of Sol").assertExists()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol"), null), created.seats.map { it.faction })
    }

    @Test
    fun `another seat is not offered a taken faction`() {
        pick(1, "Federation of Sol")
        open(2)
        compose.described("Faction of player 2: none").performClick()
        compose.onNodeWithText("The Emirates of Hacan").assertExists()
        compose.onNodeWithText("The Federation of Sol").assertDoesNotExist()
        compose.onNodeWithText("Search").performTextReplacement("Sol")
        compose.onNodeWithText("Player 1 has The Federation of Sol.").assertExists()
        compose.onNodeWithText("Search").performTextReplacement("")
        // The base game alone has no Keleres.
        compose.onNodeWithText("Keleres", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a faction can be given back`() {
        pick(1, "Federation of Sol")
        compose.described("Faction of player 1: The Federation of Sol").performClick()
        compose.onNodeWithText("No faction").performClick()
        compose.onNodeWithText("Start").performClick()
        assertNull(created.seats.first().faction)
    }

    @Test
    fun `a faction and an open picker survive the death of the process`() {
        pick(1, "Federation of Sol")
        open(2)
        compose.described("Faction of player 2: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Hacan")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Faction of Player 2").assertExists()
        compose.onNodeWithText("The Emirates of Hacan").performClick()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(FactionId("sol"), FactionId("hacan")), created.seats.take(2).map { it.faction })
    }

    @Test
    fun `the boxes are switched one by one`() {
        compose.tap("Prophecy of Kings")
        compose.tapDescribed("14 points")
        compose.onNodeWithText("Start").performClick()
        assertEquals(true, created.ruleset.pok)
        assertEquals(false, created.ruleset.thundersEdge)
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `a faction goes with the box that brought it`() {
        compose.tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        compose.tap("Prophecy of Kings")
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol")), created.seats.take(2).map { it.faction })
        assertEquals(false, created.ruleset.pok)
    }

    @Test
    fun `a faction comes back with its box, and one still allowed is never touched`() {
        compose.tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        compose.tap("Prophecy of Kings")
        open(1)
        compose.described("Faction of player 1: none").assertExists()
        compose.tap("Prophecy of Kings")
        compose.described("Faction of player 1: The Argent Flight").assertExists()
        open(2)
        compose.described("Faction of player 2: The Federation of Sol").assertExists()
    }

    @Test
    fun `a faction chosen while the box was away stays`() {
        compose.tapDescribed("3 players")
        compose.tap("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(3, "Empyrean")
        compose.tap("Prophecy of Kings")
        pick(1, "Federation of Sol")
        open(3)
        compose.described("Move player 3 up").performClick()
        compose.tap("Prophecy of Kings")
        start()
        assertEquals(
            listOf(FactionId("sol"), FactionId("empyrean"), null),
            created.seats.map { it.faction },
        )
    }

    @Test
    fun `a Keleres variant is chosen by the home it takes, and rules out that faction and the other variants`() {
        compose.tap("Prophecy of Kings")
        open(1)
        compose.described("Faction of player 1: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Keleres")
        compose.onNodeWithText("The Council Keleres - Xxcha").assertExists()
        compose.onNodeWithText("The Council Keleres - Argent").assertExists()
        compose.onNodeWithText("Search").performTextReplacement("")
        compose.onNodeWithText("The Council Keleres - Mentak").performScrollTo().performClick()
        open(2)
        compose.described("Faction of player 2: none").performClick()
        compose.onNodeWithText("The Mentak Coalition").assertDoesNotExist()
        compose.onNodeWithText("Keleres", substring = true).assertDoesNotExist()
    }

    private fun start() {
        compose.onNodeWithText("Start").performClick()
    }

    @Test
    fun `every player without a faction is dealt a different one`() {
        pick(1, "Federation of Sol")
        draw("Random factions")
        start()
        val factions = created.seats.map { it.faction }
        assertEquals(FactionId("sol"), factions.first())
        assertEquals(6, factions.filterNotNull().toSet().size)
    }

    @Test
    fun `one player draws a random faction`() {
        open(2)
        compose.described("Faction of player 2: none").performClick()
        compose.tap("Random faction")
        start()
        assertEquals(listOf(false, true), created.seats.take(2).map { it.faction != null })
    }

    @Test
    fun `pick from N deals choices that survive process death, and a tap takes one`() {
        compose.tapDescribed("3 players")
        draw("Pick from 2")
        restoration.emulateSavedInstanceStateRestore()
        val dealt = CATALOG.factions.map { it.name }
            .filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(6, dealt.size)
        compose.tap(dealt.first())
        compose.onAllNodesWithText(dealt.first(), substring = true).assertCountEquals(1)
        start()
        val taken = created.seats.mapNotNull { it.faction }.map { id -> CATALOG.factions.single { it.id == id }.name }
        assertEquals(listOf(dealt.first()), taken)
    }

    @Test
    fun `random factions can be undone, and what was chosen by hand and typed since stays`() {
        pick(1, "Federation of Sol")
        draw("Random factions")
        open(2)
        compose.described("Name of player 2").performTextReplacement("Ben")
        compose.fromMore("Undo random factions")
        start()
        assertEquals(listOf(FactionId("sol")), created.seats.mapNotNull { it.faction })
        assertEquals("Ben", created.seats[1].name)
    }

    @Test
    fun `a dealt offer comes back when the faction picked from it is cleared`() {
        val ruleset = Ruleset(SetupDraft().config, CATALOG)
        val dealt = SetupDraft().offer(2, ruleset, Random(1))
        val first = dealt.table.first()
        val offered = dealt.offered(first, ruleset)
        val picked = dealt.choose(first.id, offered.last().id, ruleset)
        assertEquals(emptyList(), picked.offered(picked.table.first(), ruleset))
        val cleared = picked.choose(first.id, null, ruleset)
        assertEquals(offered, cleared.offered(cleared.table.first(), ruleset))
    }

    @Test
    fun `the first seat is speaker until another is chosen`() {
        open(1)
        compose.described("Speaker: player 1").assertIsSelected()
        open(3)
        compose.described("Speaker: player 3").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.described("Speaker: player 3").assertIsSelected()
        start()
        assertEquals(SeatId(2), created.speaker)
    }

    @Test
    fun `a random speaker is one of the players`() {
        compose.tapDescribed("3 players")
        draw("Random speaker")
        start()
        assertTrue(created.speaker.index in 0..2)
    }

    @Test
    fun `up and down change the table order, and speaker, faction and colour go along`() {
        compose.tapDescribed("3 players")
        open(1)
        compose.described("Name of player 1").performTextReplacement("Ada")
        open(2)
        compose.described("Name of player 2").performTextReplacement("Ben")
        open(1, "Ada")
        compose.described("Faction of player 1: none").performClick()
        compose.tapAsShown("The Federation of Sol")
        compose.described("Speaker: player 1").performClick()
        compose.described("Move player 1 down").performClick()
        start()
        assertEquals(listOf("Ben", "Ada", "Player 3"), created.seats.map { it.name })
        assertEquals(listOf(null, FactionId("sol"), null), created.seats.map { it.faction })
        assertEquals(PlayerColor.Red, created.seats[1].color)
        assertEquals(SeatId(1), created.speaker)
        compose.described("Move player 2 up").performClick()
        start()
        assertEquals(listOf("Ada", "Ben", "Player 3"), created.seats.map { it.name })
    }

    @Test
    fun `galactic events of Thunder's Edge go with it, those of Codex IV stay`() {
        val edgeOnly = CATALOG.galacticEvents.first { it.firstPrinted == null }
        val codex = CATALOG.galacticEvents.first { it.firstPrinted == Box.Codex4 }
        compose.tap("Galactic events: none")
        compose.onNodeWithText(edgeOnly.name).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.tap("Thunder's Edge")
        compose.tap("Galactic events: none")
        compose.tap(edgeOnly.name)
        compose.tap(codex.name)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Galactic events: 2").assertExists()
        start()
        assertEquals(setOf(edgeOnly.id, codex.id), created.ruleset.galacticEvents)
        compose.tap("Thunder's Edge")
        start()
        assertEquals(setOf(codex.id), created.ruleset.galacticEvents)
    }

    @Test
    fun `seven players without Prophecy of Kings are advised, and start all the same`() {
        compose.tapDescribed("7 players")
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertExists()
        start()
        assertEquals(7, created.seats.size)
        compose.tap("Prophecy of Kings")
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertDoesNotExist()
    }

    @Test
    fun `the group of last time takes its places again, without factions`() {
        compose.onNodeWithText("Same players as last time").assertDoesNotExist()
        lastGroup = listOf(
            Seat(SeatId(0), "Ada", PlayerColor.Pink, FactionId("sol")),
            Seat(SeatId(1), "Ben", PlayerColor.Red),
            Seat(SeatId(2), "Cleo", PlayerColor.Blue),
            Seat(SeatId(3), "Dan", PlayerColor.Green),
        )
        compose.tap(lastGroup.joinToString { it.name })
        start()
        assertEquals(listOf("Ada", "Ben", "Cleo", "Dan"), created.seats.map { it.name })
        assertEquals(lastGroup.map { it.color }, created.seats.map { it.color })
        assertEquals(listOf(null, null, null, null), created.seats.map { it.faction })
        compose.tapDescribed("8 players")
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
        compose.tap(lastGroup.joinToString { it.name })
        start()
        assertEquals(lastConfig, created.ruleset)
    }

    @Test
    fun `a group whose options are not known leaves the boxes and the target as they are`() {
        lastGroup = listOf("Ada", "Ben", "Cleo").zip(PlayerColor.entries)
            .mapIndexed { index, (name, color) -> Seat(SeatId(index), name, color) }
        compose.tapDescribed("14 points")
        compose.tap("Prophecy of Kings")
        compose.tap(lastGroup.joinToString { it.name })
        start()
        assertEquals(listOf("Ada", "Ben", "Cleo"), created.seats.map { it.name })
        val chosen = RulesetConfig(pok = true, thundersEdge = false, vpTarget = 14, galacticEvents = emptySet())
        assertEquals(chosen, created.ruleset)
    }

    @Test
    fun `a chosen faction has its checklist before the game`() {
        open(1)
        compose.onNodeWithText("Checklist").assertDoesNotExist()
        pick(1, "Federation of Sol")
        compose.described("Setup checklist of player 1").performClick()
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
        compose.tapDescribed("7 players")
        compose.seatRow("Player 7").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed().performClick()
        compose.onNodeWithText("The game was not saved.").assertIsDisplayed()
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertIsDisplayed()
        compose.seatRow("Player 7").performScrollTo().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `the field typed in stays in sight above the keyboard`() {
        val hidden = (1..6).filter { player ->
            open(player)
            compose.described("Name of player $player").performClick()
            compose.runOnIdle { view.typeOnPhone() }
            val inSight = compose.onNodeWithContentDescription("Name of player $player").isDisplayed()
            compose.runOnIdle { view.cover() }
            !inSight
        }
        assertEquals(emptyList<Int>(), hidden)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    fun `the checklist stands under the longest faction name, both whole`() {
        pick(1, "Universities of Jol-Nar")
        val name = "Faction of player 1: The Universities of Jol-Nar"
        compose.described(name).assertWhole()
        val checklist = compose.described("Setup checklist of player 1").assertWhole().fetchSemanticsNode().boundsInRoot
        val faction = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
        assertTrue(checklist.top >= faction.bottom, "$faction $checklist")
    }

    @Test
    fun `a game that did not start says why and keeps what was entered`() {
        failure = "The game was not saved."
        compose.tapDescribed("4 players")
        open(1)
        compose.described("Name of player 1").performTextReplacement("Ada")
        compose.onNodeWithText("Start").performClick()
        compose.onNodeWithText("The game was not saved.").assertExists()
        compose.seatRow("Ada").assertExists()
        assertEquals(4, created.seats.size)
    }
}
