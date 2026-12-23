package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_INSET
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.directHitOn
import orrery.combat.fight
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG
import orrery.testkit.Script

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FightShots {
    @get:Rule
    val compose = createComposeRule()

    private val fleets = Matchup(
        attacker = Party(
            faction = FactionId("l1z1x"),
            counts = mapOf(UnitType.Flagship to 1, UnitType.Dreadnought to 2, UnitType.Fighter to 4),
            upgraded = setOf(UnitType.Dreadnought),
            modifiers = setOf(CombatModifierId("asc")),
        ),
        defender = Party(
            faction = FactionId("sol"),
            counts = mapOf(
                UnitType.Dreadnought to 1,
                UnitType.Cruiser to 3,
                UnitType.Carrier to 1,
                UnitType.Fighter to 5,
            ),
        ),
    )

    private var course by mutableStateOf(Course(checkNotNull(fleets.fight(CATALOG, seed = 3))))

    private fun show() = compose.setContent {
        StillTheme {
            FightScreen(CATALOG, course, { course = it }, seed = { 4 }, onDone = {}, onBack = {})
        }
    }

    /** As the odds of a game lead to it; Anna and Ben are the two who fight. */
    private fun inGame(name: String, matchup: Matchup, rolls: Int = 2) {
        compose.fightInGame(matchup)
        // Only the defender of the large battle has destroyers.
        val barrage = "Defender rolls".takeIf { matchup.defender.count(UnitType.Destroyer) > 0 }
        (listOfNotNull(barrage) + listOf("Attacker rolls", "Defender rolls").take(rolls)).forEach {
            compose.onNode(hasText(it, substring = true) and hasClickAction()).performClick()
        }
        compose.shoot(name)
    }

    private fun ready(name: String) {
        show()
        compose.shoot(name)
    }

    /** One side's ships are damaged and lost, and the defender is hit. */
    private fun hit(name: String) {
        var fight = course.now.roll().roll()
        while (fight.round < 2 || fight.step !is FightStep.TakeHits) {
            fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
        }
        course = Course(fight)
        show()
        compose.shoot(name)
    }

    /** Of five hits one ship sustains one, one takes two, one is given up for a single one. */
    private fun choosing(name: String) {
        course = (0L..5_000L).firstNotNullOf { seed ->
            fleets.fight(CATALOG, seed)?.roll()?.roll()?.takeIf { it.step == FightStep.TakeHits(Side.Attacker, 5) }
        }.let(::Course)
        show()
        compose.tapDescribed("Attacker [0.0.1]")
        repeat(2) { compose.tapDescribed("Attacker Super Dreadnought II #1") }
        repeat(3) { compose.tapDescribed("Attacker Super Dreadnought II #2") }
        compose.shoot(name)
    }

    private fun nextRound(name: String) {
        var fight = course.now
        while (fight.round <
            2
        ) {
            fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
        }
        course = Course(fight)
        show()
        compose.shoot(name)
    }

    private fun over(name: String) {
        var fight = course.now
        while (fight.ending ==
            null
        ) {
            fight = if (fight.step is FightStep.Roll) fight.roll() else fight.take(fight.suggestion())
        }
        course = Course(fight)
        show()
        compose.shoot(name)
    }

    private fun stalemate(name: String) {
        val harmless = Party(counts = mapOf(UnitType.Fighter to 1, UnitType.Dreadnought to 1), bonus = -9)
        course = Course(checkNotNull(Matchup(attacker = harmless, defender = harmless).fight(CATALOG, seed = 1)))
        show()
        compose.shoot(name)
    }

    private fun fast(name: String) {
        show()
        compose.tapAsShown("Fast")
        compose.tapAsShown("Fight round 1")
        compose.shoot(name)
    }

    /** Both sides have sustained, and the round has closed: the most there ever is to play on. */
    private fun sustained() {
        val hard = fleets.copy(
            attacker = fleets.attacker.copy(bonus = 2),
            defender = fleets.defender.copy(counts = fleets.defender.counts + (UnitType.Dreadnought to 2), bonus = 2),
        )
        course = (0L..5_000L).firstNotNullOf { seed ->
            var course = Course(checkNotNull(hard.fight(CATALOG, seed))).rollRound()
            while (course.now.step is FightStep.TakeHits) {
                course =
                    course.act(course.now.taking(course.now.suggestion()))
            }
            course.takeIf {
                it.now.step is FightStep.Roll && it.now.directHitOn(Side.Defender).size == 2 &&
                    it.now.defender.all { squad -> squad.lost <= 2 }
            }
        }
    }

    /** Destroyers against fewer fighters than they hit; Raid Formation then asks which ships it damages. */
    private fun barrage(name: String, rolled: Boolean = true, raid: Boolean = false, fast: Boolean = false) {
        val argent = Party(
            faction = FactionId("argent"),
            counts = mapOf(UnitType.Destroyer to 3, UnitType.Cruiser to 1),
            upgraded = setOf(UnitType.Destroyer),
        )
        val other = argent.copy(faction = FactionId("sol"))
        val foe = Party(
            faction = FactionId("letnev"),
            counts = mapOf(UnitType.Dreadnought to 3, UnitType.Destroyer to 1, UnitType.Fighter to 2),
        )
        val matchup = Matchup(attacker = if (raid) argent else other, defender = foe)
        course = (0L..5_000L).firstNotNullOf { seed ->
            matchup.fight(CATALOG, seed)?.takeIf { it.roll().salvos.single().hits == 4 }
        }.let(::Course).copy(fast = fast)
        show()
        when {
            fast -> compose.tapAsShown("Fight round 1")

            rolled -> listOf("Attacker rolls", "Defender rolls").forEach {
                compose.onNode(hasText(it, substring = true) and hasClickAction()).performClick()
            }
        }
        if (raid) compose.tapDescribed("Defender Dreadnought I #2")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun barrageReadyOnPhone() = barrage("fight-barrage-ready-phone", rolled = false)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun barrageReadyOnPhoneSideways() = barrage("fight-barrage-ready-phone-sideways", rolled = false)

    @Test
    @Config(qualifiers = PHONE)
    fun barrageOnPhone() = barrage("fight-barrage-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun barrageOnPhoneSideways() = barrage("fight-barrage-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun barrageOnTablet() = barrage("fight-barrage-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun barrageInFastOnPhone() = barrage("fight-barrage-fast-phone", fast = true)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun barrageInFastOnPhoneSideways() = barrage("fight-barrage-fast-phone-sideways", fast = true)

    @Test
    @Config(qualifiers = PHONE)
    fun raidOnPhone() = barrage("fight-raid-phone", raid = true)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun raidOnPhoneLargeText() = barrage("fight-raid-phone-large-text", raid = true)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun raidOnPhoneSideways() = barrage("fight-raid-phone-sideways", raid = true)

    @Test
    @Config(qualifiers = TABLET)
    fun raidOnTablet() = barrage("fight-raid-tablet", raid = true)

    /** A die that counts three hits, and an answer that the Mentak flagship speaks against. */
    private fun forbidden(name: String) {
        val matchup = Matchup(
            attacker = Party(faction = FactionId("mentak"), counts = mapOf(UnitType.Flagship to 1), bonus = 5),
            defender = Party(
                faction = FactionId("jolnar"),
                counts = mapOf(
                    UnitType.Flagship to 1,
                    UnitType.Dreadnought to 3,
                ),
            ),
        )
        val fight = (0L..5_000L).firstNotNullOf { seed ->
            matchup.fight(CATALOG, seed)?.roll()?.roll()?.takeIf {
                it.salvos.last().dice.any { die -> die.worth > 2 } && it.salvos.first().hits == 2
            }
        }
        course = Course(fight.take(fight.suggestion()))
        show()
        repeat(2) { compose.tapDescribed("Defender Dreadnought I #1") }
        compose.tapDescribed("Defender Dreadnought I #2")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun forbiddenOnPhone() = forbidden("fight-anyway-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun forbiddenOnPhoneSideways() = forbidden("fight-anyway-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun forbiddenOnTablet() = forbidden("fight-anyway-tablet")

    private fun sheet(name: String) {
        sustained()
        show()
        compose.tapAsShown("Play a card")
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun choosingDice(name: String) {
        sustained()
        show()
        compose.tapAsShown("Play a card")
        listOf("Attacker Fighter die 1", "Attacker Fighter die 2").forEach {
            compose.onNodeWithContentDescription(it, substring = true).performScrollTo().performClick()
        }
        compose.shoot(name, compose.onNode(isDialog()))
    }

    /** The round is open again, for the rest of the defender's hits. */
    private fun directHit(name: String) {
        sustained()
        show()
        compose.tapAsShown("Play a card")
        compose.tapAsShown("Defender: Dreadnought I #1")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun sheetOnPhone() = sheet("fight-card-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun sheetOnPhoneLargeText() = sheet("fight-card-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun sheetOnPhoneSideways() = sheet("fight-card-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun sheetOnTablet() = sheet("fight-card-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun sheetBeforeTheRollOnPhone() {
        show()
        compose.tapAsShown("Play a card")
        compose.shoot("fight-card-ready-phone", compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun choosingDiceOnPhone() = choosingDice("fight-card-dice-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun choosingDiceOnPhoneSideways() = choosingDice("fight-card-dice-phone-sideways")

    @Test
    @Config(qualifiers = PHONE)
    fun directHitOnPhone() = directHit("fight-played-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun directHitOnPhoneSideways() = directHit("fight-played-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun directHitOnTablet() = directHit("fight-played-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun readyOnPhone() = ready("fight-ready-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun readyOnTablet() = ready("fight-ready-tablet")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun readyOnPhoneSideways() = ready("fight-ready-phone-sideways")

    @Test
    @Config(qualifiers = PHONE)
    fun hitOnPhone() = hit("fight-hit-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun hitOnPhoneLargeText() = hit("fight-hit-phone-large-text")

    @Test
    @Config(qualifiers = PHONE)
    fun choosingOnPhone() = choosing("fight-choosing-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun choosingOnTablet() = choosing("fight-choosing-tablet")

    @Test
    @Config(qualifiers = TABLET)
    fun hitOnTablet() = hit("fight-hit-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun nextRoundOnPhone() = nextRound("fight-next-round-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun overOnPhone() = over("fight-over-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun overOnTablet() = over("fight-over-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun stalemateOnPhone() = stalemate("fight-stalemate-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun fastOnPhone() = fast("fight-fast-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun fastOnPhoneSideways() = fast("fight-fast-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun fastOnTablet() = fast("fight-fast-tablet")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun hitOnPhoneSideways() = hit("fight-hit-phone-sideways")

    /** Above and below the fold: the retreat, and what is not played. */
    @Test
    @Config(qualifiers = "w411dp-h1600dp-port-420dpi")
    fun nextRoundOnPhoneWhole() = nextRound("fight-next-round-phone-whole")

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun inGameOnPhone() = inGame("fight-in-game-phone", fleets)

    @Test
    @Config(qualifiers = TABLET)
    fun inGameOnTablet() = inGame("fight-in-game-tablet", fleets)

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun largeInGameOnPhone() = inGame("fight-large-in-game-phone", LargeFleets)

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun largeRolledInGameOnPhone() = inGame("fight-large-rolled-in-game-phone", LargeFleets, rolls = 1)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun largeInGameOnPhoneSideways() = inGame("fight-large-in-game-phone-sideways", LargeFleets)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun largeRolledInGameOnPhoneSideways() = inGame("fight-large-rolled-in-game-phone-sideways", LargeFleets, rolls = 1)

    /** Some dice have come down, the others still roll. */
    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun tumblingOnPhoneSideways() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.tapAsShown("Attacker rolls 8 dice")
        compose.mainClock.advanceTimeBy(1_600)
        compose.shoot("fight-tumbling-phone-sideways")
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun overOnPhoneSideways() = over("fight-over-phone-sideways")

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET)
    fun hitOnSmallPhoneSideways() = hit("fight-hit-small-phone-sideways")

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET)
    fun largeInGameOnSmallPhoneSideways() = inGame("fight-large-in-game-small-phone-sideways", LargeFleets)

    @Test
    @Config(qualifiers = SMALL_PHONE_SIDEWAYS_INSET, fontScale = 1.3f)
    fun largeInGameOnSmallPhoneSidewaysLargeText() =
        inGame("fight-large-in-game-small-phone-sideways-large-text", LargeFleets)
}
