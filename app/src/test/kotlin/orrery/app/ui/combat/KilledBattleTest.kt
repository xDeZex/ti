package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import orrery.app.described
import orrery.app.fromMore
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.UnitType.Cruiser
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** The app is killed behind a battle: what was half chosen is there again, for the same moment of it only. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class KilledBattleTest {
    @get:Rule
    val compose = createComposeRule()

    private val restoration = StateRestorationTester(compose)

    /** Plain, so that what a new process finds can be put in its place without the old screen seeing it. */
    private var course: Course? = null
    private var acts by mutableStateOf(0)

    private val matchup =
        Matchup(attacker = Party(counts = mapOf(Cruiser to 3)), defender = Party(counts = mapOf(Cruiser to 2)))

    /** A battle in which two of the attacker's three cruisers are to be hit. */
    private val twoHits = (0L..5_000L).firstNotNullOf { seed ->
        matchup.fight(CATALOG, seed)?.takeIf { it.roll().roll().step == FightStep.TakeHits(Side.Attacker, 2) }
    }

    private fun show() {
        course = Course(twoHits)
        restoration.setContent {
            StillTheme {
                FightScreen(CATALOG, shown(), {
                    course = it
                    acts++
                }, seed = { 99 }, onDone = {}, onBack = {})
            }
        }
    }

    private fun shown(): Course {
        acts // Read here, so that an act composes the screen again.
        return checkNotNull(course)
    }

    /** The battle as a new process reads it from its file: equal, and of other objects. */
    private fun Course.reread(): Course =
        courseJson.decodeFromString<SavedCourse>(courseJson.encodeToString(saved())).course()

    /** The app is killed: what it saved is read back, beside the battle as [found] then. */
    private fun kill(found: (Course) -> Course = { it }) {
        compose.waitForIdle()
        course = found(checkNotNull(course).reread())
        restoration.emulateSavedInstanceStateRestore()
    }

    private fun placeHit() {
        compose.tapAsShown("Attacker rolls 3 dice")
        compose.tapAsShown("Defender rolls 2 dice")
        compose.tapDescribed("Attacker Cruiser I #1")
    }

    private fun ship(state: String) = compose.described("Attacker Cruiser I #1")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))

    private fun shows(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun gone(text: String) = assertEquals(0, compose.onAllNodesWithText(text).fetchSemanticsNodes().size, text)

    @Test
    fun `hits half placed are there again`() {
        show()
        placeHit()
        ship("destroyed, takes 1 hit")

        kill()

        shows("Attacker: 1 hit to take")
        ship("destroyed, takes 1 hit")
    }

    @Test
    fun `not where the decision was answered meanwhile, and another one is due`() {
        show()
        placeHit()

        kill { Course(twoHits.copy(seed = twoHits.seed + 1)).actInTurn(rolls()) }

        gone("Attacker: 1 hit to take")
    }

    private fun rolls() = List(2) { { fight: Fight -> fight.rolling(fight.step as FightStep.Roll) } }

    @Test
    fun `the card sheet is there again, with the die picked in it`() {
        show()
        compose.tapAsShown("Attacker rolls 3 dice")
        compose.tapAsShown("Play a card")
        compose.onNode(
            hasContentDescription("die 1:", substring = true),
        ).performScrollTo().performClick()
        shows("Roll 1 of the attacker's dice again")

        kill()

        shows("Roll 1 of the attacker's dice again")
    }

    @Test
    fun `the card sheet stays closed on another battle`() {
        show()
        compose.tapAsShown("Play a card")

        kill { Course(twoHits.copy(seed = twoHits.seed + 1)) }

        gone("Played by")
    }

    @Test
    fun `a half typed name of a card is there again`() {
        show()
        compose.tapAsShown("Play a card")
        compose.tapDescribedAsShown("On the attacker's rolls: +1")
        compose.fromMore("Cards played")
        compose.tapAsShown("+1 on the attacker's rolls in round 1")
        compose.onNode(hasSetTextAction()).performTextInput("fighter p")

        kill()

        shows("Which card was it?")
        shows("fighter p")
        shows("Fighter Prototype")
    }

    @Test
    fun `the app keeps the hits of its battle`() {
        val device = Device()
        var app = device.start()
        app.combat.begin(null, Course(twoHits))
        app.navigator.open(Screen.Skirmish)
        restoration.setContent { Shell(app) }
        placeHit()

        compose.waitForIdle()
        app = device.start()
        restoration.emulateSavedInstanceStateRestore()

        shows("Attacker: 1 hit to take")
    }
}
