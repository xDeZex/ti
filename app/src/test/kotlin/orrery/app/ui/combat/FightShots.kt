package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Cargo
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Rollers
import orrery.combat.ShipState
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
        val barrage = "Bartholomew the Great rolls".takeIf { matchup.defender.count(UnitType.Destroyer) > 0 }
        (listOfNotNull(barrage) + listOf("Anna rolls", "Bartholomew the Great rolls").take(rolls)).forEach {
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
                    it.now.defender.all { squad -> squad.lost <= 2 } &&
                    it.now.attacker.all { squad -> squad.standing > 0 }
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
            fast -> compose.tapAsShown("Roll the barrage")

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

    /** What to shoot of the space cannon. */
    private enum class Cannon { Ready, Hit, Room, Fast, Sheet, Over }

    /** Three PDS and a flagship that has cannon, against ships that carry something; Maneuvering Jets cancel a hit. */
    private fun cannon(name: String, at: Cannon) {
        val attacker = Party(
            faction = FactionId("xxcha"),
            counts = mapOf(UnitType.Flagship to 1, UnitType.Cruiser to 1, UnitType.Pds to 3),
        )
        val carrying = Party(
            faction = FactionId("sol"),
            counts = mapOf(
                UnitType.Carrier to 1,
                UnitType.Dreadnought to 1,
                UnitType.Fighter to 3,
                UnitType.Pds to 2,
            ),
            modifiers = setOf(CombatModifierId("mjets")),
            cargo = Cargo(infantry = 1),
        )
        val alone = Party(faction = FactionId("sol"), counts = mapOf(UnitType.Cruiser to 1))
        val matchup = Matchup(attacker = attacker, defender = if (at == Cannon.Over) alone else carrying)
        course = (0L..5_000L).firstNotNullOf { seed ->
            matchup.fight(CATALOG, seed)?.takeIf { it.roll().salvos.single().hits == 2 }
        }.let(::Course).copy(fast = at == Cannon.Fast)
        show()
        if (at != Cannon.Ready) {
            compose.onNode(hasText("Attacker rolls", substring = true) and hasClickAction()).performClick()
        }
        when (at) {
            Cannon.Ready, Cannon.Hit, Cannon.Fast -> Unit

            Cannon.Room -> {
                compose.tapDescribed("Defender Advanced Carrier I")
                compose.tapAsShown("Take 1 hit")
                compose.tapDescribed("Defender Fighter I #1")
            }

            Cannon.Sheet -> compose.tapAsShown("Play a card")

            Cannon.Over -> compose.tapAsShown("Take 1 hit")
        }
        if (at == Cannon.Sheet) compose.shoot(name, compose.onNode(isDialog())) else compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun cannonReadyOnPhone() = cannon("fight-cannon-ready-phone", Cannon.Ready)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun cannonReadyOnPhoneLargeText() = cannon("fight-cannon-ready-phone-large-text", Cannon.Ready)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun cannonReadyOnPhoneSideways() = cannon("fight-cannon-ready-phone-sideways", Cannon.Ready)

    @Test
    @Config(qualifiers = TABLET)
    fun cannonReadyOnTablet() = cannon("fight-cannon-ready-tablet", Cannon.Ready)

    @Test
    @Config(qualifiers = PHONE)
    fun cannonHitOnPhone() = cannon("fight-cannon-hit-phone", Cannon.Hit)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun cannonHitOnPhoneSideways() = cannon("fight-cannon-hit-phone-sideways", Cannon.Hit)

    @Test
    @Config(qualifiers = TABLET)
    fun cannonHitOnTablet() = cannon("fight-cannon-hit-tablet", Cannon.Hit)

    @Test
    @Config(qualifiers = PHONE)
    fun cannonRoomOnPhone() = cannon("fight-cannon-room-phone", Cannon.Room)

    @Test
    @Config(qualifiers = PHONE)
    fun cannonInFastOnPhone() = cannon("fight-cannon-fast-phone", Cannon.Fast)

    @Test
    @Config(qualifiers = PHONE)
    fun cannonSheetOnPhone() = cannon("fight-cannon-card-phone", Cannon.Sheet)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun cannonSheetOnPhoneLargeText() = cannon("fight-cannon-card-phone-large-text", Cannon.Sheet)

    @Test
    @Config(qualifiers = PHONE)
    fun noCombatOnPhone() = cannon("fight-no-combat-phone", Cannon.Over)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun noCombatOnPhoneSideways() = cannon("fight-no-combat-phone-sideways", Cannon.Over)

    /** What to shoot of an ambush by two of three ships, against ships that can sustain. */
    private fun ambush(name: String, rolled: Boolean, fast: Boolean = false) {
        val attacker = Party(
            faction = FactionId("mentak"),
            counts = mapOf(UnitType.Cruiser to 2, UnitType.Destroyer to 1),
        )
        val defender = Party(
            faction = FactionId("sol"),
            counts = mapOf(UnitType.Dreadnought to 1, UnitType.Carrier to 1, UnitType.Fighter to 3),
        )
        val matchup = Matchup(attacker = attacker, defender = defender)
        course = (0L..5_000L).firstNotNullOf { seed ->
            matchup.fight(CATALOG, seed)?.takeIf { it.roll().salvos.single().hits == 1 }
        }.let(::Course).copy(fast = fast)
        show()
        if (rolled) compose.tapAsShown("Attacker rolls 2 ambush dice")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun ambushReadyOnPhone() = ambush("fight-ambush-ready-phone", rolled = false)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun ambushReadyOnPhoneLargeText() = ambush("fight-ambush-ready-phone-large-text", rolled = false)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun ambushReadyOnPhoneSideways() = ambush("fight-ambush-ready-phone-sideways", rolled = false)

    @Test
    @Config(qualifiers = TABLET)
    fun ambushReadyOnTablet() = ambush("fight-ambush-ready-tablet", rolled = false)

    @Test
    @Config(qualifiers = PHONE)
    fun ambushHitOnPhone() = ambush("fight-ambush-hit-phone", rolled = true)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun ambushHitOnPhoneLargeText() = ambush("fight-ambush-hit-phone-large-text", rolled = true)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun ambushHitOnPhoneSideways() = ambush("fight-ambush-hit-phone-sideways", rolled = true)

    @Test
    @Config(qualifiers = TABLET)
    fun ambushHitOnTablet() = ambush("fight-ambush-hit-tablet", rolled = true)

    @Test
    @Config(qualifiers = PHONE)
    fun ambushInFastOnPhone() = ambush("fight-ambush-fast-phone", rolled = true, fast = true)

    /** Assault Cannon against several kinds of ship, one of them chosen, or against the only one there is. */
    private fun assault(name: String, alone: Boolean = false) {
        val attacker = Party(
            faction = FactionId("l1z1x"),
            counts = mapOf(UnitType.Dreadnought to 2, UnitType.Cruiser to 1),
            modifiers = setOf(CombatModifierId("asc")),
        )
        val defender = Party(
            faction = FactionId("sol"),
            counts = if (alone) {
                mapOf(UnitType.Cruiser to 1)
            } else {
                mapOf(UnitType.Dreadnought to 1, UnitType.Carrier to 2, UnitType.Fighter to 3)
            },
        )
        course = Course(checkNotNull(Matchup(attacker = attacker, defender = defender).fight(CATALOG, seed = 1)))
        show()
        if (!alone) compose.tapDescribed("Defender Advanced Carrier I #1")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun assaultOnPhone() = assault("fight-assault-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun assaultOnPhoneLargeText() = assault("fight-assault-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun assaultOnPhoneSideways() = assault("fight-assault-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun assaultOnTablet() = assault("fight-assault-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun overBeforeTheDiceOnPhone() = assault("fight-over-before-dice-phone", alone = true)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun overBeforeTheDiceOnPhoneLargeText() = assault("fight-over-before-dice-phone-large-text", alone = true)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun overBeforeTheDiceOnPhoneSideways() = assault("fight-over-before-dice-phone-sideways", alone = true)

    @Test
    @Config(qualifiers = TABLET)
    fun overBeforeTheDiceOnTablet() = assault("fight-over-before-dice-tablet", alone = true)

    private fun cardDice(name: String) {
        sustained()
        show()
        compose.tapAsShown("Play a card")
        repeat(3) { compose.tapDescribed("How many dice plus 1") }
        compose.onNodeWithText("Roll 4 dice", substring = true).performScrollTo()
        compose.shoot("fight-card-roll-$name", compose.onNode(isDialog()))
        compose.onNodeWithText("Roll 4 dice", substring = true).performClick()
        compose.shoot("fight-card-rolled-$name")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun cardDiceOnPhone() = cardDice("phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun cardDiceOnPhoneLargeText() = cardDice("phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun cardDiceOnPhoneSideways() = cardDice("phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun cardDiceOnTablet() = cardDice("tablet")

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

    /** Above and below the fold: the retreat. */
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

    private fun inSheet(name: String, act: () -> Unit) {
        sustained()
        show()
        compose.tapAsShown("Play a card")
        act()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun oneDie(name: String) = inSheet(name) {
        compose.onNodeWithContentDescription("Attacker Fighter die 1", substring = true).performScrollTo()
            .performClick()
    }

    private fun shipsChosen(name: String) = inSheet(name) {
        val squad = course.now.standingSquads(Side.Defender).first { it.standing > 1 }
        squad.ships.filter { it.state != ShipState.Lost }.take(2).forEach {
            compose.tapDescribed("Defender ${squad.nameOf(it)}")
        }
    }

    private fun sheetEnd(name: String) = inSheet(name) {
        compose.onNodeWithText("The battle ends as a draw").performScrollTo()
    }

    /** Two dice have an amount of their own, one of them rolled again before. */
    private fun changedDie(name: String) {
        course = Course(
            listOf(
                Play.ChangeDie(Side.Attacker, die = 1, amount = 3),
                Play.Reroll(Side.Attacker, setOf(5)),
                Play.ChangeDie(Side.Attacker, die = 5, amount = -1),
            ).fold(course.now.roll()) { fight, play -> fight.perform(fight.playing(Side.Attacker, play)) },
        )
        show()
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun changedDieOnPhone() = changedDie("fight-die-changed-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun changedDieOnPhoneSideways() = changedDie("fight-die-changed-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun changedDieOnTablet() = changedDie("fight-die-changed-tablet")

    /** One of three cruisers has another die, and the defender leaves after the round. */
    private fun retreat(name: String) {
        val ship = course.now.squads(Side.Defender).first { it.card.type == UnitType.Cruiser }.ships.first().id
        course = course.act(course.now.playing(Side.Defender, Play.ExtraDie(Side.Defender, ship)))
            .actInTurn(announcing(Side.Defender))
        show()
        compose.tapAsShown("Retreat")
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun retreatOnPhone() = retreat("fight-retreat-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun retreatOnPhoneLargeText() = retreat("fight-retreat-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun retreatOnPhoneSideways() = retreat("fight-retreat-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun retreatOnTablet() = retreat("fight-retreat-tablet")

    /** The battle is won, and more is left than there is room for. */
    private fun crowdedAtTheEnd(name: String) {
        course = Course(crowded.won())
        show()
        (1..2).forEach { compose.tapDescribed("Attacker Fighter I #$it") }
        compose.shoot("fight-room-$name")
        compose.tapDescribed("Attacker Fighter I #2")
        (1..2).forEach { compose.tapDescribed("Attacker Infantry I #$it") }
        compose.tapAsShown("Remove 3 units without room")
        compose.shoot("fight-room-over-$name")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun crowdedOnPhone() = crowdedAtTheEnd("phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun crowdedOnPhoneLargeText() = crowdedAtTheEnd("phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun crowdedOnPhoneSideways() = crowdedAtTheEnd("phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun crowdedOnTablet() = crowdedAtTheEnd("tablet")

    private fun kindBonus(name: String) = inSheet(name) {
        compose.onNode(hasText("Fighter") and isSelectable()).performScrollTo().performClick()
        compose.tap("In every later round too")
    }

    private fun doubt(name: String) {
        val matchup = Matchup(
            attacker = Party(counts = mapOf(UnitType.Dreadnought to 2), bonus = 10),
            defender = Party(counts = mapOf(UnitType.Dreadnought to 2), upgraded = setOf(UnitType.Dreadnought)),
        )
        var fight = checkNotNull(matchup.fight(CATALOG, seed = 1)).roll().roll()
        while (fight.step is FightStep.TakeHits) fight = fight.take(fight.suggestion())
        course = Course(fight)
        show()
        compose.tapAsShown("Play a card")
        compose.tapAsShown("Defender: Dreadnought II #1")
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun blocked(name: String) {
        show()
        listOf("Attacker has to retreat after round 1", "The attacker cannot retreat").forEach {
            compose.tapAsShown("Play a card")
            compose.tap(it)
        }
        compose.onNode(hasText("Attacker") and isSelectable()).performScrollTo().performClick()
        compose.onNodeWithText("Anyway").performScrollTo()
        compose.shoot(name)
    }

    /** Three cards in two rounds, one of them named. */
    private fun played() {
        sustained()
        val bonus = Play.Bonus(Side.Attacker, 1, ships = Rollers.OfType(UnitType.Fighter), wholeBattle = true)
        val hit = course.now.playing(Side.Attacker, bonus)
        course = course.act(hit)
        course = course.act(course.now.naming(0, "Fighter Prototype"))
        course = course.act(course.now.playing(Side.Defender, Play.CancelHits(Side.Defender, 1)))
        val sustained = course.now.directHitOn(Side.Defender).firstOrNull()
        if (sustained != null) {
            course = course.act(course.now.playing(Side.Attacker, Play.DirectHit(Side.Defender, sustained.ship.id)))
        }
        show()
        compose.onAllNodesWithContentDescription("More").fetchSemanticsNodes().forEach { _ ->
            compose.onNodeWithContentDescription("More").performClick()
        }
        compose.tapAsShown("Cards played")
    }

    private fun log(name: String) {
        played()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun naming(name: String) {
        played()
        compose.onNodeWithText("1 hit on the defender cancelled").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("sh")
        compose.shoot(name, compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun oneDieOnPhone() = oneDie("fight-card-die-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun oneDieOnPhoneLargeText() = oneDie("fight-card-die-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun oneDieOnPhoneSideways() = oneDie("fight-card-die-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun oneDieOnTablet() = oneDie("fight-card-die-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun shipsChosenOnPhone() = shipsChosen("fight-card-ships-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun shipsChosenOnPhoneLargeText() = shipsChosen("fight-card-ships-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun shipsChosenOnPhoneSideways() = shipsChosen("fight-card-ships-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun shipsChosenOnTablet() = shipsChosen("fight-card-ships-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun sheetEndOnPhone() = sheetEnd("fight-card-end-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun sheetEndOnPhoneLargeText() = sheetEnd("fight-card-end-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun sheetEndOnPhoneSideways() = sheetEnd("fight-card-end-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun sheetEndOnTablet() = sheetEnd("fight-card-end-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun doubtOnPhone() = doubt("fight-card-doubt-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun doubtOnPhoneLargeText() = doubt("fight-card-doubt-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun doubtOnPhoneSideways() = doubt("fight-card-doubt-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun doubtOnTablet() = doubt("fight-card-doubt-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun blockedOnPhone() = blocked("fight-retreat-stopped-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun blockedOnPhoneLargeText() = blocked("fight-retreat-stopped-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun blockedOnPhoneSideways() = blocked("fight-retreat-stopped-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun blockedOnTablet() = blocked("fight-retreat-stopped-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun logOnPhone() = log("fight-cards-played-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun logOnPhoneLargeText() = log("fight-cards-played-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun logOnPhoneSideways() = log("fight-cards-played-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun logOnTablet() = log("fight-cards-played-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun namingOnPhone() = naming("fight-card-name-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun namingOnPhoneLargeText() = naming("fight-card-name-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun namingOnPhoneSideways() = naming("fight-card-name-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun namingOnTablet() = naming("fight-card-name-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun kindBonusOnPhone() = kindBonus("fight-card-bonus-phone")

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun kindBonusOnPhoneLargeText() = kindBonus("fight-card-bonus-phone-large-text")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun kindBonusOnPhoneSideways() = kindBonus("fight-card-bonus-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun kindBonusOnTablet() = kindBonus("fight-card-bonus-tablet")
}
