package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineDispatcher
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
import orrery.combat.Matchup
import orrery.combat.Party

/** Whoever rolls a battle has not been told what is likely, unless they asked. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CombatFacesTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private var app by mutableStateOf(device.start())

    private fun show() = compose.setContent { key(app) { Shell(app) } }

    private fun fromHome() {
        show()
        compose.onNodeWithText("Combat").performClick()
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
    }

    private fun noOdds() {
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Attacker wins", substring = true)).assertDoesNotExist()
        compose.onNodeWithText("Working out the odds").assertDoesNotExist()
    }

    @Test
    fun `it opens on the battle, and the odds are a tap away where no battle is begun`() {
        fromHome()
        noOdds()
        compose.onNodeWithText("Start the battle").assertIsDisplayed()

        compose.tapDescribedAsShown("Odds")
        compose.awaitOdds()
        compose.onNodeWithText("Start the battle").assertDoesNotExist()

        compose.tapDescribedAsShown("Battle")
        noOdds()
        compose.onNodeWithText("Start the battle").assertIsDisplayed()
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
    fun `a start shows no odds that nobody asked for`() {
        fromHome()
        compose.tapDescribedAsShown("Odds")
        compose.awaitOdds()

        app = device.start()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(Screen.Battle, app.navigator.current) }
        noOdds()
    }
}
