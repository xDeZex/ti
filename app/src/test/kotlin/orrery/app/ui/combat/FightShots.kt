package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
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
        val seats = defaultSeats(6).mapIndexed { index, seat ->
            val name = listOf("Anna", "Bartholomew the Great", "Cleo", "Dan", "Eve", "Finn")[index]
            seat.copy(name = name, faction = listOf("l1z1x", "sol").getOrNull(index)?.let(::FactionId))
        }
        val app = Device().start(Script(createGame(seats, BASE_GAME)), Screen.Combat)
        compose.setContent { Shell(app) }
        compose.tapDescribed("Attacker is Anna")
        compose.tapDescribed("Defender is Bartholomew the Great")
        for ((side, party) in Side.entries.associateWith(matchup::party)) {
            party.counts.forEach { (type, count) ->
                repeat(count) { compose.tapDescribed("More: ${side.label} ${type.label}") }
            }
        }
        compose.tapAsShown("Fight it out")
        listOf("Attacker rolls", "Defender rolls").take(rolls).forEach {
            compose.onNode(hasText(it, substring = true) and hasClickAction()).performClick()
        }
        compose.shoot(name)
    }

    private val large = Matchup(
        attacker = Party(
            counts = mapOf(
                UnitType.Flagship to 1,
                UnitType.WarSun to 2,
                UnitType.Dreadnought to 5,
                UnitType.Cruiser to 4,
                UnitType.Fighter to 9,
            ),
        ),
        defender = Party(
            counts = mapOf(
                UnitType.Dreadnought to 5,
                UnitType.Carrier to 4,
                UnitType.Cruiser to 6,
                UnitType.Destroyer to 5,
                UnitType.Fighter to 10,
            ),
        ),
    )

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
        compose.tapDescribed("Attacker [0.0.1] 1")
        repeat(2) { compose.tapDescribed("Attacker Super Dreadnought II 1") }
        repeat(3) { compose.tapDescribed("Attacker Super Dreadnought II 2") }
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
    fun largeInGameOnPhone() = inGame("fight-large-in-game-phone", large)

    @Test
    @Config(qualifiers = PHONE_INSET)
    fun largeRolledInGameOnPhone() = inGame("fight-large-rolled-in-game-phone", large, rolls = 1)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun largeInGameOnPhoneSideways() = inGame("fight-large-in-game-phone-sideways", large)
}
