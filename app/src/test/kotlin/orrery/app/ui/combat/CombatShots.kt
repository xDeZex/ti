package orrery.app.ui.combat

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.Catalog
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Cargo
import orrery.combat.Course
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.testkit.game

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CombatShots {
    @get:Rule
    val compose = createComposeRule()

    private val space = Matchup(
        attacker = Party(
            faction = FactionId("l1z1x"),
            counts = mapOf(UnitType.Flagship to 1, UnitType.Dreadnought to 2, UnitType.Fighter to 4),
            upgraded = setOf(UnitType.Dreadnought),
            modifiers = setOf(CombatModifierId("asc")),
        ),
        defender = Party(
            counts = mapOf(UnitType.Cruiser to 3, UnitType.Carrier to 1, UnitType.Fighter to 5, UnitType.Pds to 2),
            bonus = 1,
        ),
    )
    private val ground = Matchup(
        field = Battlefield.Ground,
        attacker = Party(
            faction = FactionId("sol"),
            counts = mapOf(UnitType.Infantry to 4, UnitType.Mech to 1, UnitType.Dreadnought to 2),
        ),
        defender = Party(
            faction = FactionId("titans"),
            counts = mapOf(UnitType.Infantry to 3, UnitType.Pds to 1),
        ),
        rounds = 2,
    )

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("combat-phone", space)

    @Test
    @Config(qualifiers = PHONE)
    fun oddsOnPhone() = shoot("combat-odds-phone", space, CombatFace.Odds)

    @Test
    @Config(qualifiers = TABLET)
    fun oddsOnTablet() = shoot("combat-odds-tablet", space, CombatFace.Odds)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun oddsOnPhoneLargeText() = shoot("combat-odds-phone-large-text", space, CombatFace.Odds)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun oddsOnPhoneSideways() = shoot("combat-odds-phone-sideways", space, CombatFace.Odds)

    /** All four outcomes, at the largest text a phone can be set to. */
    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun oddsOnPhoneLargestText() = shoot("combat-odds-phone-largest-text", ground, CombatFace.Odds)

    @Test
    @Config(qualifiers = PHONE)
    fun oddsBesideABattle() = left("combat-odds-battle-left-phone", face = CombatFace.Odds)

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-420dpi")
    fun wholePhonePage() = shoot("combat-phone-whole", space, CombatFace.Odds)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("combat-tablet", space)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun largeTextOnPhone() = shoot("combat-phone-large-text", space)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun phoneSideways() = shoot("combat-phone-sideways", space)

    /** Something damaged and on board, with all of it unfolded. */
    private fun beforehand(name: String) {
        val attacker = space.attacker.copy(
            faction = FactionId("cabal"),
            damaged = mapOf(UnitType.Dreadnought to 1),
            cargo = Cargo(infantry = 2, mechs = 1, spaceDock = true),
        )
        compose.setContent {
            StillTheme { CombatScreen(Catalog.load(), space.copy(attacker = attacker), onChange = {}, onBack = {}) }
        }
        compose.onNodeWithText("Damaged ships and cargo").performScrollTo().performClick()
        compose.onNodeWithText("Defender's cargo is known").performScrollTo()
        compose.shoot(name)
    }

    /** As most players leave it. */
    @Test
    @Config(qualifiers = PHONE)
    fun beforehandClosedOnPhone() {
        compose.setContent { StillTheme { CombatScreen(Catalog.load(), space, onChange = {}, onBack = {}) } }
        compose.onNodeWithText("Damaged ships and cargo").performScrollTo()
        compose.shoot("combat-beforehand-closed-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun beforehandOnPhone() = beforehand("combat-beforehand-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun beforehandOnPhoneLargeText() = beforehand("combat-beforehand-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun beforehandOnPhoneSideways() = beforehand("combat-beforehand-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun beforehandOnTablet() = beforehand("combat-beforehand-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun groundOnPhone() = shoot("combat-ground-phone", ground)

    @Test
    @Config(qualifiers = TABLET)
    fun groundOnTablet() = shoot("combat-ground-tablet", ground)

    @Test
    @Config(qualifiers = PHONE)
    fun inGameOnPhone() = inGame("combat-in-game-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun inGameOnTablet() = inGame("combat-in-game-tablet")

    /** A battle that was left, once other fleets are entered, or when it is [over]. */
    private fun left(name: String, over: Boolean = false, face: CombatFace = CombatFace.Battle) {
        val catalog = Catalog.load()
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Cruiser to 1)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 1)),
        )
        var fight = checkNotNull(fleets.fight(catalog, seed = 1))
        while (over && fight.ending == null) {
            fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
        }
        val now = if (over) fleets else space
        compose.setContent {
            StillTheme {
                CombatScreen(catalog, now, onChange = {}, onBack = {}, battle = Course(fight), face = face)
            }
        }
        if (face == CombatFace.Odds) compose.awaitOdds()
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun leftOnPhone() = left("combat-battle-left-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun leftOnPhoneLargeText() = left("combat-battle-left-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun leftOnPhoneSideways() = left("combat-battle-left-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun leftOnTablet() = left("combat-battle-left-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun overOnPhone() = left("combat-battle-over-phone", over = true)

    /** After Done: clean sides, and the last battle to have back. */
    private fun last(name: String) {
        val catalog = Catalog.load()
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Cruiser to 1)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 1)),
        )
        var fight = checkNotNull(fleets.fight(catalog, seed = 1))
        while (fight.ending == null) {
            fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
        }
        compose.setContent {
            StillTheme { CombatScreen(catalog, Matchup(), onChange = {}, onBack = {}, lastBattle = Course(fight)) }
        }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun lastOnPhone() = last("combat-last-battle-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun lastOnPhoneSideways() = last("combat-last-battle-phone-sideways")

    private fun inGame(name: String) {
        val app = Device().start(game(seats = 3) {}, Screen.Combat)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }

    private fun shoot(name: String, matchup: Matchup, face: CombatFace = CombatFace.Battle) {
        val catalog = Catalog.load()
        compose.setContent { StillTheme { CombatScreen(catalog, matchup, onChange = {}, onBack = {}, face = face) } }
        if (face == CombatFace.Odds) compose.awaitOdds()
        compose.shoot(name)
    }
}
