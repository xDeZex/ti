package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.StillTheme
import orrery.app.assertInReach
import orrery.app.assertWhole
import orrery.app.tapAsShown
import orrery.catalog.UnitType
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.standing
import orrery.testkit.CATALOG

/** On a phone on its side the dice or their result, the ships to choose from and the button are there at once. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE_SIDEWAYS_INSET)
class SidewaysTest {
    @get:Rule
    val compose = createComposeRule()

    private var course by mutableStateOf<Course?>(null)

    private fun outside(matchup: Matchup) {
        course = (0L..5_000L).firstNotNullOf { seed ->
            matchup.fight(CATALOG, seed)?.takeIf { it.rollAll().step is FightStep.TakeHits }
        }.let(::Course)
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), {
                    course = it
                }, seed = { 7 }, onDone = {}, onBack = {})
            }
        }
    }

    /** Who fights on each side, where a game knows them. */
    private var players = emptyMap<Side, String>()

    private fun name(side: Side) = players[side] ?: side.label

    /** As it is read out. */
    private fun inFull(side: Side) = players[side]?.let { "$it (${side.label.lowercase()})" } ?: side.label

    private fun inGame() {
        players = mapOf(Side.Attacker to "Anna", Side.Defender to "Bartholomew the Great")
        compose.fightInGame(LargeFleets)
    }

    private fun button(text: String) = compose.onNode(hasText(text, substring = true) and hasClickAction())

    private fun shows(text: String) =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** The tab of [side], with how many dice it has or how many hit. */
    private fun result(side: Side) = compose.onNode(
        hasText(name(side)) and
            (hasText("dice", substring = true) or hasText("hit", substring = true) or hasText("no barrage")) and
            !hasClickAction() and !hasText(":", substring = true),
    )

    private fun lane(side: String) = compose.onNode(hasContentDescription(side, substring = true))

    private fun ofSide(side: Side) = SemanticsMatcher("a ship of ${side.label}") { node ->
        hasContentDescription("${side.label} ", substring = true).matches(node) && hasClickAction().matches(node)
    }

    /** Takes the hits that are due as suggested, once it is seen that they could be chosen. */
    private fun takeHits() {
        val side = Side.entries.first { shows("${it.label}: ") || shows("(${it.label.lowercase()}): ") }
        button("Take ").assertWhole()
        button("Play a card").assertInReach()
        val first = compose.onAllNodes(ofSide(side)).onFirst().fetchSemanticsNode()
        // What a finger needs of it. Its lower edge may lie under the dock where large text meets a small phone.
        val seen = with(first.layoutInfo.density) { first.boundsInRoot.height.toDp() }
        assertTrue(seen >= 48.dp, "only $seen of a ship of ${side.label} is in sight")
        if (shows("Suggest")) button("Suggest").assertInReach().performClick()
        button("Take ").assertInReach().performClick()
    }

    /** Only one side of the large battle has one. */
    private fun rollBarrage(): Boolean {
        if (!shows("barrage dice")) return false
        compose.onNodeWithText("Anti-fighter barrage").assertIsDisplayed()
        Side.entries.forEach { result(it).assertWhole() }
        lane("To roll").assertIsDisplayed()
        button("barrage dice").assertInReach().performClick()
        // What came of it.
        assertTrue(shows("barrage"))
        return true
    }

    private fun fightItOut() {
        val barrage = rollBarrage()
        button("${name(Side.Attacker)} rolls").assertInReach()
        button("Play a card").assertInReach()
        Side.entries.forEach { result(it).assertWhole() }
        // The dice of a barrage lie until the next roll.
        if (!barrage) lane("To roll").assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        button("${name(Side.Attacker)} rolls").performClick()
        compose.mainClock.advanceTimeBy(500)
        button("Show all").assertInReach()
        button("Play a card").assertInReach()
        Side.entries.forEach { result(it).assertWhole() }
        lane("Rolling").assertIsDisplayed()
        compose.mainClock.autoAdvance = true

        button("${name(Side.Defender)} rolls").assertInReach().performClick()
        Side.entries.forEach { result(it).assertWhole() }
        while (shows("Take ")) takeHits()

        compose.tapAsShown("Fast")
        while (!shows("Done")) {
            Side.entries.forEach {
                compose.onNodeWithContentDescription("${inFull(it)}: ", substring = true).assertWhole()
            }
            if (shows("Fight round")) button("Fight round").assertInReach().performClick() else takeHits()
        }
        button("Done").assertInReach()
        button("Play a card").assertInReach()
        button("Fight again").assertInReach()
    }

    private val small = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 2)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
    )

    /** Too many dice to draw any. */
    private val huge = Party(counts = mapOf(UnitType.WarSun to 12, UnitType.Fighter to 60))

    @Test
    fun `a battle that is over says who keeps what`() {
        val fight = checkNotNull(small.fight(CATALOG, 1))
        val lost = fight.standing(Side.Attacker).map { it.id }.toSet()
        course = Course(fight).act(fight.playing(Side.Defender, Play.Destroy(Side.Attacker, lost)))
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, checkNotNull(course), { course = it }, seed = { 7 }, onDone = {}, onBack = {})
            }
        }
        compose.onNodeWithText("Defender keeps", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a small battle`() {
        outside(small)
        fightItOut()
    }

    @Test
    fun `a large battle`() {
        outside(LargeFleets)
        fightItOut()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET)
    fun `a large battle on a small phone`() {
        outside(LargeFleets)
        fightItOut()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET, fontScale = 1.3f)
    fun `more dice than could be drawn, on a small phone with large text`() {
        outside(Matchup(attacker = huge, defender = huge))
        fightItOut()
    }

    @Test
    fun `a large battle in a game`() {
        inGame()
        fightItOut()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET, fontScale = 1.3f)
    fun `a large battle in a game on a small phone with large text`() {
        inGame()
        fightItOut()
    }

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET, fontScale = 1.3f)
    fun `space cannon on a small phone with large text`() {
        val battery = LargeFleets.defender.copy(counts = LargeFleets.defender.counts + (UnitType.Pds to 6))
        outside(Matchup(attacker = battery, defender = battery))
        compose.onNodeWithText("Space cannon").assertIsDisplayed()
        lane("To roll").assertIsDisplayed()
        button("Hold fire").assertInReach()
        button("Play a card").assertInReach()
        button("Attacker rolls 6 cannon dice").assertInReach().performClick()
        while (shows("Take ")) takeHits()
        button("Hold fire").assertInReach().performClick()
        button("barrage dice").assertInReach()
    }

    @Test
    fun `the ships of the next to lose some are shown from the top`() {
        outside(LargeFleets)
        rollBarrage()
        button("Attacker rolls").performClick()
        button("Defender rolls").performClick()
        compose.onNodeWithContentDescription("Attacker Fighter I #9").performScrollTo()
        button("Suggest").performClick()
        button("Take ").performClick()
        assertTrue(shows("Defender: "))
        compose.onNodeWithContentDescription("Defender Dreadnought I #1").assertInReach()
    }

    @Test
    fun `the dice that lie open are those that hit`() {
        outside(LargeFleets)
        rollBarrage()
        button("Attacker rolls").performClick()
        button("Defender rolls").performClick()
        compose.onNodeWithContentDescription("Carrier: ", substring = true).assertIsDisplayed()
        button("Suggest").performClick()
        button("Take ").performClick()
        compose.onNodeWithContentDescription("War sun: ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Defender: ", substring = true).assertWhole()
    }
}
