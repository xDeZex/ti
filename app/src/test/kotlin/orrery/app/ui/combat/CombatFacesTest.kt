package orrery.app.ui.combat

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineDispatcher
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.fromMore
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.app.tapDescribedAsShown
import orrery.catalog.Catalog
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Course
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.combat.taking
import orrery.testkit.CATALOG
import orrery.testkit.game

/** Whoever rolls a battle has not been told what is likely, unless they asked. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CombatFacesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    private fun show() = compose.setContent { key(app) { Shell(app) } }

    private fun fromHome() {
        show()
        compose.onNodeWithText("Combat").performClick()
        enterShips()
    }

    private fun enterShips() {
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
    }

    private fun noOdds() {
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Attacker wins", substring = true)).assertDoesNotExist()
        compose.onNodeWithText("Working out the odds").assertDoesNotExist()
    }

    private fun showOdds() {
        compose.onNodeWithText("Odds").performClick()
        compose.awaitOdds()
    }

    private fun systemBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun `it opens on the battle, with one act to the odds and one back`() {
        fromHome()
        noOdds()
        // No control with the two as equals.
        compose.onNodeWithContentDescription("Battle").assertDoesNotExist()
        compose.onNodeWithContentDescription("Odds").assertDoesNotExist()
        compose.onNodeWithText("Start the battle").assertIsDisplayed()

        showOdds()
        compose.onNode(hasText("Odds") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Start the battle").assertDoesNotExist()

        compose.onNodeWithText("Battle").performClick()
        noOdds()
        compose.onNodeWithText("Start the battle").assertIsDisplayed()
    }

    @Test
    fun `the odds are a place of their own, and system back leaves them for the battle side`() {
        fromHome()
        showOdds()
        systemBack()
        noOdds()
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
        compose.onNodeWithText("Start the battle").assertIsDisplayed()

        systemBack()
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    @Test
    fun `in a game, system back and the arrow lead from the odds to the battle side`() {
        app = device.start(game(seats = 3), Screen.Combat)
        show()
        enterShips()
        for (back in listOf(::systemBack, { compose.tapDescribedAsShown("Back") })) {
            showOdds()
            back()
            noOdds()
            compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
            compose.onNodeWithText("Odds").assertIsDisplayed()
        }
    }

    @Test
    fun `the odds have their own row under Tools, and their link leads to the battle side`() {
        app = device.start(game(seats = 3), Screen.Tools)
        show()
        compose.onNodeWithText("Odds").performClick()
        enterShips()
        compose.awaitOdds()
        systemBack()
        compose.runOnIdle { assertEquals(Screen.Tools, app.navigator.current) }

        showOdds()
        compose.onNodeWithText("Battle").performClick()
        noOdds()
        compose.runOnIdle { assertEquals(Screen.Combat, app.navigator.current) }
        systemBack()
        compose.runOnIdle { assertEquals(Screen.Tools, app.navigator.current) }
    }

    @Test
    fun `a battle continued from the odds does not lead back to them`() {
        fromHome()
        compose.tapAsShown("Start the battle")
        compose.tapDescribedAsShown("Back")
        showOdds()
        compose.tapAsShown("Continue the battle")
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()
        systemBack()
        noOdds()
        compose.onNodeWithText("Odds").assertIsDisplayed()
    }

    @Test
    fun `the link on odds opened over a battle returns to that battle`() {
        fromHome()
        compose.tapAsShown("Start the battle")
        compose.fromMore("Odds")
        compose.awaitOdds()
        compose.onNodeWithText("Battle").performClick()
        compose.onNodeWithText("Attacker rolls 1 die").assertIsDisplayed()
    }

    @Test
    fun `on the face of the battle the odds are not even worked out`() {
        var asked = 0
        val counting = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                asked++
            }
        }
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Cruiser to 1)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 1)),
        )
        compose.setContent { CombatScreen(Catalog.load(), fleets, onChange = {}, onBack = {}, worker = counting) }
        compose.waitForIdle()
        assertEquals(0, asked)
    }

    @Test
    fun `from a battle to the odds and back to it, and the sides show no odds afterwards`() {
        fromHome()
        compose.tapAsShown("Start the battle")
        compose.onNodeWithText("Attacker rolls 1 die").performClick()

        compose.fromMore("Odds")
        compose.awaitOdds()
        compose.onNodeWithText("not of the battle as it stands", substring = true).assertIsDisplayed()
        compose.tapDescribedAsShown("Back")
        compose.onNodeWithText("Defender rolls 1 die").assertIsDisplayed()

        compose.fromMore("Odds")
        compose.tapAsShown("Continue the battle")
        compose.onNodeWithText("Defender rolls 1 die").assertIsDisplayed()

        // One back leaves the battle: the odds did not pile up over it.
        compose.tapDescribedAsShown("Back")
        compose.onNodeWithText("Continue the battle").assertIsDisplayed()
        noOdds()
    }

    @Test
    fun `odds looked at from home do not show when a game's combat is opened`() {
        fromHome()
        showOdds()
        compose.runOnIdle {
            app.navigator.home()
            app.startGame(game(seats = 3).log.liveActs.first().events)
            app.navigator.open(Screen.Combat)
        }
        noOdds()
        compose.onNodeWithText("Odds").assertIsDisplayed()
    }

    @Test
    fun `sides that name a faction that is gone crash neither face`() {
        device.fileSystem.createDirectories("/files".toPath())
        device.fileSystem.write("/files/sides.json".toPath()) {
            writeUtf8(
                """[{"matchup":{"field":"Ground","attacker":{"faction":"gone","counts":{"infantry":2,"mech":1},""" +
                    """"upgraded":["infantry"],"modifiers":["nosuch"]},"defender":{"counts":{"infantry":1}}}}]""",
            )
        }
        app = device.start()
        show()
        compose.onNodeWithText("Combat").performClick()
        compose.runOnIdle {
            assertEquals("gone", app.combat.matchup(null).attacker.faction?.value, "the sides are read")
        }
        showOdds()
        compose.onNodeWithText("Battle").performClick()
        compose.tapAsShown("Start the battle")
        compose.runOnIdle { assertEquals(Battlefield.Ground, app.combat.battle(null)?.now?.field) }
    }

    @Test
    fun `a start shows no odds that nobody asked for`() {
        fromHome()
        showOdds()

        app = device.start()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
        noOdds()
    }

    @Test
    fun `combat left on the odds opens on the battle again`() {
        fromHome()
        showOdds()
        compose.tapDescribedAsShown("Back")
        compose.tapDescribedAsShown("Back")

        compose.onNodeWithText("Combat").performClick()
        noOdds()
    }

    @Test
    fun `hits half placed are still there after a look at the odds`() {
        halfPlaced()
        compose.fromMore("Odds")
        compose.awaitOdds()
        compose.tapDescribedAsShown("Back")

        compose.onNodeWithText("all hits placed", substring = true).assertExists()
    }

    @Test
    fun `hits half placed are gone once they were taken and undone during a look at the odds`() {
        val hit = halfPlaced()
        compose.fromMore("Odds")
        compose.awaitOdds()
        compose.runOnIdle {
            app.combat.play(null, hit.act(hit.now.taking(hit.now.step as FightStep.TakeHits, hit.now.suggestion())))
        }
        compose.waitForIdle()
        compose.runOnIdle { app.combat.play(null, hit) }
        compose.waitForIdle()
        compose.tapDescribedAsShown("Back")

        compose.onNodeWithText("all hits placed", substring = true).assertDoesNotExist()
    }

    /** A ground battle with one hit to take among three units, and the unit for it chosen. */
    private fun halfPlaced(): Course {
        compose.setContent { key(app) { Shell(app) } }
        val fleets = Matchup(
            Battlefield.Ground,
            attacker = Party(counts = mapOf(UnitType.Infantry to 3)),
            defender = Party(counts = mapOf(UnitType.Infantry to 3)),
        )
        val hit = (0L..500L).firstNotNullOf { seed ->
            val fight = assertNotNull(fleets.fight(CATALOG, seed)).roll().roll()
            fight.takeIf { (it.step as? FightStep.TakeHits)?.hits == 1 }?.let(::Course)
        }
        compose.runOnIdle {
            app.navigator.open(Screen.Battle)
            app.combat.choose(null, fleets)
            app.combat.play(null, hit)
        }
        compose.tapAsShown("Continue the battle")
        compose.tapAsShown("Suggest")
        compose.onNodeWithText("all hits placed", substring = true).assertExists()
        return hit
    }
}
