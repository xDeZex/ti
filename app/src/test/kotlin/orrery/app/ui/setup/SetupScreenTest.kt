package orrery.app.ui.setup

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import orrery.app.openSeat
import orrery.app.seatRow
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
    private fun choose(segment: String) = described(segment).performClick()
    private fun open(number: Int, name: String = "Player $number") = compose.openSeat(number, name)

    private fun draw(lots: String) {
        press("Draw lots")
        tap(lots)
    }

    @Test
    fun `count, target, names and colours are taken over`() {
        choose("4 players")
        choose("14 points")
        open(1)
        described("Name of player 1").performTextReplacement(" Ada ")
        described("Pink").performClick()
        open(2)
        described("Name of player 2").performTextReplacement(" ")
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf("Ada", "Player 2", "Player 3", "Player 4"), created.seats.map { it.name })
        assertEquals(PlayerColor.Pink, created.seats.first().color)
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `what was entered survives the death of the process`() {
        choose("4 players")
        choose("14 points")
        open(1)
        described("Name of player 1").performTextReplacement("Ada")
        described("Pink").performClick()
        open(2)
        restoration.emulateSavedInstanceStateRestore()
        described("Green").performClick()
        compose.onNodeWithText("Start").performClick()
        assertEquals(4, created.seats.size)
        assertEquals("Ada", created.seats[0].name)
        assertEquals(listOf(PlayerColor.Pink, PlayerColor.Green), created.seats.take(2).map { it.color })
        assertEquals(14, created.ruleset.vpTarget)
    }

    private fun pick(player: Int, faction: String) {
        open(player)
        described("Faction of player $player: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement(faction)
        compose.onNodeWithText("The $faction").performClick()
    }

    @Test
    fun `a faction is found by search, is optional and goes into the game`() {
        choose("3 players")
        pick(2, "Federation of Sol")
        described("Faction of player 2: The Federation of Sol").assertExists()
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol"), null), created.seats.map { it.faction })
    }

    @Test
    fun `another seat is not offered a taken faction`() {
        pick(1, "Federation of Sol")
        open(2)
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
        open(2)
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
        press("Prophecy of Kings")
        choose("14 points")
        compose.onNodeWithText("Start").performClick()
        assertEquals(true, created.ruleset.pok)
        assertEquals(false, created.ruleset.thundersEdge)
        assertEquals(14, created.ruleset.vpTarget)
    }

    @Test
    fun `a faction goes with the box that brought it`() {
        press("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        press("Prophecy of Kings")
        compose.onNodeWithText("Start").performClick()
        assertEquals(listOf(null, FactionId("sol")), created.seats.take(2).map { it.faction })
        assertEquals(false, created.ruleset.pok)
    }

    @Test
    fun `a faction comes back with its box, and one still allowed is never touched`() {
        press("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(2, "Federation of Sol")
        press("Prophecy of Kings")
        open(1)
        described("Faction of player 1: none").assertExists()
        press("Prophecy of Kings")
        described("Faction of player 1: The Argent Flight").assertExists()
        open(2)
        described("Faction of player 2: The Federation of Sol").assertExists()
    }

    @Test
    fun `a faction chosen while the box was away stays`() {
        choose("3 players")
        press("Prophecy of Kings")
        pick(1, "Argent Flight")
        pick(3, "Empyrean")
        press("Prophecy of Kings")
        pick(1, "Federation of Sol")
        open(3)
        described("Move player 3 up").performClick()
        press("Prophecy of Kings")
        start()
        assertEquals(
            listOf(FactionId("sol"), FactionId("empyrean"), null),
            created.seats.map { it.faction },
        )
    }

    @Test
    fun `a Keleres variant is chosen by the home it takes, and rules out that faction and the other variants`() {
        press("Prophecy of Kings")
        open(1)
        described("Faction of player 1: none").performClick()
        compose.onNodeWithText("Search").performTextReplacement("Keleres")
        compose.onNodeWithText("The Council Keleres - Xxcha").assertExists()
        compose.onNodeWithText("The Council Keleres - Argent").assertExists()
        compose.onNodeWithText("Search").performTextReplacement("")
        compose.onNodeWithText("The Council Keleres - Mentak").performScrollTo().performClick()
        open(2)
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
        draw("Random factions")
        start()
        val factions = created.seats.map { it.faction }
        assertEquals(FactionId("sol"), factions.first())
        assertEquals(6, factions.filterNotNull().toSet().size)
    }

    @Test
    fun `one player draws a random faction`() {
        open(2)
        described("Faction of player 2: none").performClick()
        press("Random faction")
        start()
        assertEquals(listOf(false, true), created.seats.take(2).map { it.faction != null })
    }

    @Test
    fun `pick from N deals choices that survive process death, and a tap takes one`() {
        choose("3 players")
        draw("Pick from 2")
        restoration.emulateSavedInstanceStateRestore()
        val dealt = CATALOG.factions.map { it.name }
            .filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(6, dealt.size)
        press(dealt.first())
        compose.onAllNodesWithText(dealt.first(), substring = true).assertCountEquals(1)
        start()
        val taken = created.seats.mapNotNull { it.faction }.map { id -> CATALOG.factions.single { it.id == id }.name }
        assertEquals(listOf(dealt.first()), taken)
    }

    @Test
    fun `the first seat is speaker until another is chosen`() {
        open(1)
        described("Speaker: player 1").assertIsSelected()
        open(3)
        described("Speaker: player 3").performClick()
        restoration.emulateSavedInstanceStateRestore()
        described("Speaker: player 3").assertIsSelected()
        start()
        assertEquals(SeatId(2), created.speaker)
    }

    @Test
    fun `a random speaker is one of the players`() {
        choose("3 players")
        draw("Random speaker")
        start()
        assertTrue(created.speaker.index in 0..2)
    }

    @Test
    fun `up and down change the table order, and speaker, faction and colour go along`() {
        choose("3 players")
        open(1)
        described("Name of player 1").performTextReplacement("Ada")
        open(2)
        described("Name of player 2").performTextReplacement("Ben")
        open(1, "Ada")
        described("Faction of player 1: none").performClick()
        tap("The Federation of Sol")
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
    fun `galactic events come with Thunder's Edge and go with it`() {
        val event = CATALOG.galacticEvents.first()
        compose.onNodeWithText("Galactic events", substring = true).assertDoesNotExist()
        press("Thunder's Edge")
        press("Galactic events: none")
        press(event.name)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Galactic events: 1").assertExists()
        start()
        assertEquals(setOf(event.id), created.ruleset.galacticEvents)
        press("Thunder's Edge")
        start()
        assertEquals(emptySet(), created.ruleset.galacticEvents)
    }

    @Test
    fun `seven players without Prophecy of Kings are advised, and start all the same`() {
        choose("7 players")
        compose.onNodeWithText("7 players need Prophecy of Kings.").assertExists()
        start()
        assertEquals(7, created.seats.size)
        press("Prophecy of Kings")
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
        press(lastGroup.joinToString { it.name })
        start()
        assertEquals(listOf("Ada", "Ben", "Cleo", "Dan"), created.seats.map { it.name })
        assertEquals(lastGroup.map { it.color }, created.seats.map { it.color })
        assertEquals(listOf(null, null, null, null), created.seats.map { it.faction })
        choose("8 players")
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
        press(lastGroup.joinToString { it.name })
        start()
        assertEquals(lastConfig, created.ruleset)
    }

    @Test
    fun `a group whose options are not known leaves the boxes and the target as they are`() {
        lastGroup = listOf("Ada", "Ben", "Cleo").zip(PlayerColor.entries)
            .mapIndexed { index, (name, color) -> Seat(SeatId(index), name, color) }
        choose("14 points")
        press("Prophecy of Kings")
        press(lastGroup.joinToString { it.name })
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
        choose("7 players")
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
    fun `the checklist stands under the longest faction name, both whole`() {
        pick(1, "Universities of Jol-Nar")
        val name = "Faction of player 1: The Universities of Jol-Nar"
        described(name).assertWhole()
        val checklist = described("Setup checklist of player 1").assertWhole().fetchSemanticsNode().boundsInRoot
        val faction = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
        assertTrue(checklist.top >= faction.bottom, "$faction $checklist")
    }

    @Test
    fun `a game that did not start says why and keeps what was entered`() {
        failure = "The game was not saved."
        choose("4 players")
        open(1)
        described("Name of player 1").performTextReplacement("Ada")
        compose.onNodeWithText("Start").performClick()
        compose.onNodeWithText("The game was not saved.").assertExists()
        compose.seatRow("Ada").assertExists()
        assertEquals(4, created.seats.size)
    }
}
