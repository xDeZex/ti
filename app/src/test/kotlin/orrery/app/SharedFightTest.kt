package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.FightScreen
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.due
import orrery.app.ui.combat.playing
import orrery.app.ui.combat.shared
import orrery.app.ui.combat.taking
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.damageable
import orrery.sync.Reign
import orrery.testkit.BEN
import orrery.testkit.CATALOG

/** The battle of a shared game as one device shows it. [BattleSyncTest] has what goes on between two. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class SharedFightTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: AppState

    private val begun = AnnaOnBen.rolledUntil { true }
    private val hit = AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) }
    private val hits = "Ben: " + assertNotNull(hit.now.due(gameOfFactions().state)).words
    private val taken = (hit.now.step as FightStep.TakeHits).hits.let { if (it == 1) "1 hit" else "$it hits" }
    private val over = generateSequence(begun) {
        if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
    }.first { it.now.step == null }

    private fun show(course: Course, screen: Screen.InGame) {
        app = Device().startShared(course, screen)
        val sharing = FakeSharing(SharingState.Following(connected = true), Claims(mine = setOf(BEN)))
        compose.setContent { Shell(app, sharing = sharing) }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun change(act: AppState.() -> Unit) = compose.runOnIdle { app.act() }

    @Test
    fun `a battle that others begin takes nobody's screen, and is one tap away on Now`() {
        show(begun, Screen.Now)
        assertEquals(Screen.Now, app.navigator.current)
        change { others(hit) }
        assertEquals(Screen.Now, app.navigator.current)
        compose.onNodeWithText(hits).performClick()
        compose.waitForIdle()
        assertEquals(Screen.Fight, app.navigator.current)
        change { others(null) }
        compose.waitForIdle()
        assertEquals(Screen.Now, app.navigator.current, "a battle that is gone is left")
        assertEquals(false, shows("Battle"))
    }

    @Test
    fun `the hits and the player of a card are told by the player's name`() {
        show(hit, Screen.Fight)
        compose.onNodeWithText("Ben (defender): $taken to take").assertExists()
        compose.tapAsShown("Play a card")
        compose.onNode(hasText("Ben", substring = true) and isSelectable() and hasAnyAncestor(isDialog()))
            .assertIsSelected()
        compose.onNode(hasText("Anna", substring = true) and isSelectable() and hasAnyAncestor(isDialog()))
            .assertExists()
    }

    @Test
    fun `whoever looks at how it ended leaves when they want to`() {
        show(over, Screen.Fight)
        change { elsewhere(null) }
        compose.onNodeWithText("Done").assertExists()
        compose.onNodeWithText("The shared game has no battle any more.").assertIsDisplayed()
        assertEquals(false, shows("Fight again"))
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Now, app.navigator.current)
        assertNull(app.combat.battle(app.session.state.value?.id))
    }

    @Test
    fun `out of reach it is shown without anything to do, and goes on again after`() {
        show(hit, Screen.Fight)
        val take = hasText("Take ", substring = true) and hasClickAction()
        assertEquals(1, compose.onAllNodes(take).fetchSemanticsNodes().size)
        change { cutOff() }
        assertEquals(0, compose.onAllNodes(take).fetchSemanticsNodes().size)
        assertEquals(false, shows("Play a card"))
        assertEquals(false, shows("Suggest"))
        compose.onNodeWithText("once this device is connected again", substring = true).assertIsDisplayed()
        change { others(begun) }
        assertEquals(1, compose.onAllNodes(hasText("Attacker rolls", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun `under a host with an older app it goes on here, and one line says why it is alone`() {
        show(hit, Screen.Fight)
        val older = "needs a newer Orrery to share battles"
        assertEquals(0, compose.onAllNodesWithText(older, substring = true).fetchSemanticsNodes().size)
        change { olderHost() }
        compose.onNodeWithText(older, substring = true).assertExists()
        compose.tapAsShown("Suggest")
        compose.onNode(hasText("Take ", substring = true) and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(false, app.combat.battle(app.session.state.value?.id)?.now?.waitsForHits(Side.Defender))
    }

    /** What another device says to this one. */
    private fun AppState.elsewhere(course: Course?) {
        val battles = checkNotNull(combat.shared)
        val shown = checkNotNull(battles.of(session.state.value?.id))
        val text = course?.let { courseJson.encodeToString(checkNotNull(it.shared())) }
        val battle = SharedBattle(Stamp(Reign(0, ""), 0, "${shown.id}+"), BATTLE_VERSION, text)
        battles.told(from = 1, BattleWord(battle, shown.id).encode())
    }

    @Test
    fun `a result that is read stays until Done, though others begin another battle`() {
        show(over, Screen.Fight)
        change { elsewhere(begun.again(seed = 77)) }
        compose.onNodeWithText("Another device has begun a new battle.").assertIsDisplayed()
        change { elsewhere(begun.again(seed = 77).roll()) }
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Now, app.navigator.current)
        assertEquals(77, app.combat.battle(app.session.state.value?.id)?.now?.seed)
        compose.onNodeWithText("Battle").performClick()
        compose.waitForIdle()
        assertEquals(false, shows("Another device has begun a new battle."))
    }

    @Test
    fun `whoever fights a battle that others put away is told so`() {
        show(begun, Screen.Fight)
        change { elsewhere(null) }
        compose.waitForIdle()
        assertEquals(Screen.Now, app.navigator.current)
        assertEquals("The shared game has no battle any more.", app.session.state.value?.problem)
    }

    @Test
    fun `a shared battle put away with Done is had back from the odds`() {
        show(over, Screen.Combat)
        compose.tapAsShown("See how it ended")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertNull(app.combat.battle(app.session.state.value?.id))
        compose.tapAsShown("Bring back the last battle")
        compose.waitForIdle()
        assertEquals(Screen.Fight, app.navigator.current)
        assertEquals(over.now, app.combat.battle(app.session.state.value?.id)?.now)
    }

    @Test
    fun `deleting a shared game leaves nothing of its battle, on disk or in memory`() {
        app = Device().startShared(begun, Screen.Combat)
        val id = checkNotNull(app.session.state.value).id
        app.navigator.home()
        runBlocking { app.delete(id, Dispatchers.Unconfined) }
        assertNull(app.combat.battle(id))
        app.restore(id)
        app.openGame(id)
        assertNull(app.combat.battle(id))
    }

    @Test
    fun `Done out of reach only leaves the screen`() {
        show(over, Screen.Fight)
        change { cutOff() }
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Now, app.navigator.current)
        assertNull(app.session.state.value?.problem)
        assertNotNull(app.combat.battle(app.session.state.value?.id))
    }

    /** The attacker's ship is damaged, by whoever has another device in hand. */
    private fun Course.elsewhere(): Course {
        val ship = now.damageable(Side.Attacker).first().id
        return act(now.playing(Side.Defender, Play.Damage(Side.Attacker, setOf(ship))))
    }

    @Test
    fun `hits that are being placed stay so while others act, until there are other hits to take`() {
        val hit = AnnaOnBen.rolledUntil { it.step == FightStep.TakeHits(Side.Defender, hits = 2) }
        show(hit, Screen.Fight)
        compose.tapAsShown("Suggest")
        compose.onNodeWithText("Ben (defender): all hits placed", substring = true).assertExists()
        val after = hit.elsewhere()
        change { others(after) }
        compose.onNodeWithText("Ben (defender): all hits placed", substring = true).assertExists()
        change { others(after.act(after.now.playing(Side.Attacker, Play.AddHits(Side.Defender, 1)))) }
        compose.onNodeWithText("Ben (defender): 3 hits to take").assertExists()
    }

    @Test
    fun `hits that are taken just as the other side acts are still placed when the question is back`() {
        val hit = AnnaOnBen.rolledUntil { it.step == FightStep.TakeHits(Side.Defender, hits = 2) }
        show(hit, Screen.Fight)
        compose.tapAsShown("Suggest")
        compose.tapAsShown("Take 2 hits")
        // The other side was faster: what was taken goes again.
        change { others(hit.elsewhere()) }
        compose.onNodeWithText("Ben (defender): all hits placed", substring = true).assertExists()
    }

    @Test
    fun `a card that comes too late leaves the sheet open`() {
        var offered = 0
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, hit, {}, seed = { 1 }, onDone = {}, onBack = {}, onCard = {
                    offered++
                    false
                })
            }
        }
        compose.tapAsShown("Play a card")
        val die = hasContentDescription("Attacker Dreadnought", substring = true) and
            hasContentDescription(" die 1", substring = true) and hasAnyAncestor(isDialog())
        compose.onNode(die).performScrollTo().performClick()
        compose.tapAsShown("Roll 1 of the attacker's dice again")
        assertEquals(1, offered)
        compose.onNodeWithText("Played by").assertExists()
    }

    @Test
    fun `the sheet for a card stays open while others act, with nothing chosen that may be another die by now`() {
        show(hit, Screen.Fight)
        compose.tapAsShown("Play a card")
        val die = hasContentDescription("Attacker Dreadnought", substring = true) and
            hasContentDescription(" die 1", substring = true) and hasAnyAncestor(isDialog())
        compose.onNode(die).performScrollTo().performClick()
        compose.onNodeWithText("Roll 1 of the attacker's dice again").assertExists()
        change { others(hit.elsewhere()) }
        compose.onNodeWithText("Played by").assertExists()
        assertEquals(false, shows("Roll 1 of the attacker's dice again"))
        compose.onNode(die).performScrollTo().performClick()
        compose.tapAsShown("Roll 1 of the attacker's dice again")
        assertEquals(false, shows("Played by"))
        assertEquals(2, app.combat.battle(app.session.state.value?.id)?.now?.plays?.size)
    }

    @Test
    fun `the sheet for a card closes when nothing can be played any more`() {
        show(hit, Screen.Fight)
        compose.tapAsShown("Play a card")
        change { cutOff() }
        assertEquals(false, shows("Played by"))
        change { others(hit.elsewhere()) }
        assertEquals(false, shows("Played by"), "nor does it come back by itself")
    }
}
