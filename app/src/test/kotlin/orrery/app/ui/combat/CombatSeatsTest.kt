package orrery.app.ui.combat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.fromMore
import orrery.app.roll
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.TechId
import orrery.catalog.UnitType
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.game.SeatId
import orrery.game.event.ActiveSeatSet
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.gainTech
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.tech

/** Anna plays Sol, Ben L1Z1X, and Cleo has chosen no faction. */
private fun table(): Script {
    val players = listOf("Anna" to "sol", "Ben" to "l1z1x", "Cleo" to null)
    val seats = defaultSeats(3).map { seat ->
        val (name, faction) = players[seat.id.index]
        seat.copy(name = name, faction = faction?.let(::FactionId))
    }
    return Script(createGame(seats, BASE_GAME))
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class CombatSeatsTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = Party(counts = mapOf(UnitType.Cruiser to 2), upgraded = setOf(UnitType.Cruiser), bonus = 1)

    private fun ComposeContentTestRule.attackedBy(who: String) = onNodeWithContentDescription("Attacker faction")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, who))

    @Test
    fun `an untracked seat sets its faction and keeps what was chosen by hand`() {
        val party = chosen.playedBy(table().state, ANNA)

        assertEquals(chosen.copy(faction = FactionId("sol")), party)
    }

    @Test
    fun `a tracked seat sets exactly its upgrades and keeps the units`() {
        val play = table()
        play.tech(BEN, "dn2")

        val party = chosen.playedBy(play.state, BEN)

        assertEquals(chosen.copy(faction = FactionId("l1z1x"), upgraded = setOf(UnitType.Dreadnought)), party)
    }

    @Test
    fun `upgrades chosen for another faction do not carry over`() {
        val party = chosen.copy(faction = FactionId("l1z1x")).playedBy(table().state, ANNA)

        assertEquals(emptySet(), party.upgraded)
    }

    @Test
    fun `a seat without a faction leaves the faction`() {
        val before = chosen.copy(faction = FactionId("sol"))

        assertEquals(before.copy(player = CLEO.index), before.playedBy(table().state, CLEO))
    }

    @Test
    fun `a seat without a faction shows as chosen and names its side`() {
        val state = table().state
        var matchup by mutableStateOf(Matchup())
        compose.setContent { CombatScreen(CATALOG, matchup, onChange = { matchup = it }, game = state) }

        compose.choose(Side.Attacker, "Cleo")
        compose.attackedBy("Cleo, Any faction")
        assertEquals("Cleo", state.playerOf(matchup.attacker)?.name)

        compose.choose(Side.Attacker, "Anna")
        compose.attackedBy("Anna, Federation of Sol")
    }

    @Test
    fun `a faction chosen by hand stays with the seat, unless another seat plays it`() {
        val state = table().state
        val cleo = Party().playedBy(state, CLEO)

        assertEquals("Cleo", state.playerOf(cleo.fielding(state, FactionId("hacan")))?.name)
        assertEquals("Ben", state.playerOf(cleo.fielding(state, FactionId("l1z1x")))?.name)
    }

    @Test
    fun `a Mentak seat with its breakthrough brings it along`() {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("mentak").takeIf { _ -> it.id == ANNA }) }
        val play = Script(createGame(seats, EDGE_GAME))
        val corsair = CombatModifierId("mentakbt")
        assertEquals(emptySet(), chosen.playedBy(play.state, ANNA).modifiers)

        play.breakthrough(ANNA)

        assertEquals(setOf(corsair), chosen.playedBy(play.state, ANNA).modifiers)
        assertEquals(emptySet(), chosen.playedBy(play.state, BEN).modifiers)
    }

    @Test
    fun `a player is chosen in the row of a side, which then names them`() {
        val play = table()
        play.tech(BEN, "dn2")
        var matchup by mutableStateOf(Matchup(attacker = chosen))
        compose.setContent { CombatScreen(CATALOG, matchup, onChange = { matchup = it }, game = play.state) }

        compose.choose(Side.Attacker, "Anna")
        compose.choose(Side.Defender, "Ben")

        assertEquals(chosen.copy(faction = FactionId("sol")), matchup.attacker)
        assertEquals(FactionId("l1z1x"), matchup.defender.faction)
        assertEquals(setOf(UnitType.Dreadnought), matchup.defender.upgraded)
        compose.attackedBy("Anna, Federation of Sol")
    }

    @Test
    fun `in a seat's turn that seat attacks until somebody changes the sides`() {
        val play = table()
        play.act { listOf(PhaseEntered(Phase.Action), ActiveSeatSet(BEN)) }
        val app = Device().start(play, Screen.Combat)
        compose.setContent { Shell(app) }
        compose.attackedBy("Ben, L1Z1X Mindnet")

        compose.fromMore("Clear")
        compose.attackedBy("Any faction")
    }

    @Test
    fun `the seat on turn attacks without a faction too`() {
        val play = table()
        play.act { listOf(PhaseEntered(Phase.Action), ActiveSeatSet(CLEO)) }
        play.tech(CLEO, "dn2")

        val sides = play.state.untouchedSides()

        assertEquals(Matchup(attacker = Party().playedBy(play.state, CLEO)), sides)
        assertEquals("Cleo", play.state.playerOf(sides.attacker)?.name)
        assertEquals(setOf(UnitType.Dreadnought), sides.attacker.upgraded)
    }

    @Test
    fun `a battle of two keeps what was entered for them, and others start without units`() {
        val state = table().state
        fun sides(attacker: Party, defender: Party) = Matchup(attacker = attacker, defender = defender)
        fun bare(seat: SeatId) = Party().playedBy(state, seat)
        val entered = sides(Party(counts = chosen.counts).playedBy(state, ANNA), chosen.playedBy(state, CLEO))

        assertEquals(entered, state.sidesOf(entered, ANNA, CLEO))
        assertEquals(sides(bare(ANNA), bare(BEN)), state.sidesOf(entered, ANNA, BEN))
        assertEquals(sides(bare(CLEO), bare(ANNA)), state.sidesOf(entered, CLEO, ANNA))
    }

    @Test
    fun `the upgrades of a chosen seat follow its technologies, also when the sides are read anew`() {
        val play = table()
        val device = Device()
        val app = device.start(play, Screen.Combat)
        compose.setContent { Shell(app) }
        compose.choose(Side.Defender, "Ben")
        val game = checkNotNull(app.session.state.value).id

        app.session.perform { gainTech(BEN, TechId("dn2")) }
        compose.waitForIdle()

        fun upgrades(of: AppState) = of.combat.matchup(game, state = of.session.state.value?.game).defender.upgraded
        assertEquals(setOf(UnitType.Dreadnought), upgrades(app))
        assertEquals(setOf(UnitType.Dreadnought), upgrades(device.start()))
    }

    @Test
    fun `Done leaves clean sides, though they have followed the game since they were entered`() {
        val app = Device().start(table(), Screen.Combat)
        compose.setContent { Shell(app) }
        compose.choose(Side.Attacker, "Anna")
        compose.choose(Side.Defender, "Ben")
        compose.tapDescribed("More: Attacker Cruiser")
        compose.tapDescribed("More: Defender Cruiser")
        val game = checkNotNull(app.session.state.value).id
        app.session.perform { gainTech(BEN, TechId("dn2")) }
        compose.waitForIdle()
        compose.tapAsShown("Start the battle")
        compose.waitForIdle()

        app.session.perform { gainTech(BEN, TechId("cr2")) }
        val over = generateSequence(checkNotNull(app.combat.battle(game))) {
            if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
        }.first { it.now.step == null }
        compose.runOnIdle { app.combat.play(game, over) }
        compose.tapAsShown("Done")
        compose.waitForIdle()

        assertEquals(Matchup(), app.combat.matchup(game))
    }

    @Test
    fun `upgrades that the table set by hand stay`() {
        val before = table()
        val after = table()
        after.tech(BEN, "dn2")
        val entered = Matchup(defender = Party().playedBy(before.state, BEN))
        val given = before.state.givenTo(entered)
        assertEquals(setOf(UnitType.Dreadnought), after.state.following(entered, given).defender.upgraded)

        val byHand = entered.copy(defender = entered.defender.copy(upgraded = setOf(UnitType.Fighter)))

        assertEquals(null, before.state.givenTo(byHand)[BEN.index]?.upgraded)
        assertEquals(byHand, after.state.following(byHand, before.state.givenTo(byHand)))
    }

    @Test
    fun `outside a game there are no seats to choose`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Combat").performClick()
        compose.tapDescribed("Attacker faction")

        compose.onNodeWithContentDescription("Attacker is", substring = true).assertDoesNotExist()
    }
}
