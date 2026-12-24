package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.FactionId
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.testkit.CATALOG

/** The battle for a planet, at each of its steps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GroundShots {
    @get:Rule
    val compose = createComposeRule()

    private val invasion = Matchup(
        field = Battlefield.Ground,
        attacker = Party(
            faction = FactionId("letnev"),
            counts = mapOf(UnitType.WarSun to 1, UnitType.Dreadnought to 1, UnitType.Mech to 1, UnitType.Infantry to 4),
        ),
        defender = Party(
            faction = FactionId("sol"),
            counts = mapOf(UnitType.Mech to 1, UnitType.Infantry to 5, UnitType.Pds to 2),
        ),
    )

    /** The first moment of the first battle that is as [wanted]. */
    private fun shoot(name: String, wanted: (Fight) -> Boolean) {
        val fight = (0L..5_000L).firstNotNullOf { seed ->
            generateSequence(invasion.fight(CATALOG, seed)) { it.next() }.firstOrNull(wanted)
        }
        var course by mutableStateOf(Course(fight))
        compose.setContent {
            StillTheme {
                FightScreen(CATALOG, course, { course = it }, seed = { 4 }, onDone = {}, onBack = {})
            }
        }
        compose.shoot(name)
    }

    private fun Fight.next(): Fight? = when (step) {
        null -> null
        is FightStep.Roll -> roll()
        else -> take(suggestion())
    }

    private fun bombing(name: String) = shoot(name) { true }

    private fun defending(name: String) = shoot(name) { it.step == FightStep.Roll(Side.Defender, RollType.SpaceCannon) }

    private fun fighting(name: String) = shoot(name) { it.round == 2 && it.step is FightStep.TakeHits }

    private fun taken(name: String) = shoot(name) { it.ending == Ending.Won(Side.Attacker) }

    private fun held(name: String) = shoot(name) { it.ending == Ending.Won(Side.Defender) }

    @Test
    @Config(qualifiers = PHONE)
    fun bombingOnPhone() = bombing("fight-ground-bombardment-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun bombingOnPhoneLargeText() = bombing("fight-ground-bombardment-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun bombingOnPhoneSideways() = bombing("fight-ground-bombardment-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun bombingOnTablet() = bombing("fight-ground-bombardment-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun defendingOnPhone() = defending("fight-ground-defence-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun defendingOnPhoneLargeText() = defending("fight-ground-defence-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun defendingOnPhoneSideways() = defending("fight-ground-defence-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun defendingOnTablet() = defending("fight-ground-defence-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun fightingOnPhone() = fighting("fight-ground-round-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun fightingOnPhoneLargeText() = fighting("fight-ground-round-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun fightingOnPhoneSideways() = fighting("fight-ground-round-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun fightingOnTablet() = fighting("fight-ground-round-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun takenOnPhone() = taken("fight-ground-taken-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun takenOnPhoneLargeText() = taken("fight-ground-taken-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun takenOnPhoneSideways() = taken("fight-ground-taken-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun takenOnTablet() = taken("fight-ground-taken-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun heldOnPhone() = held("fight-ground-held-phone")
}
