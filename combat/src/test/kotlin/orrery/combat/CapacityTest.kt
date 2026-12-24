package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.UnitType
import orrery.catalog.UnitType.Carrier
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.catalog.UnitType.Infantry
import orrery.catalog.UnitType.Mech
import orrery.catalog.UnitType.SpaceDock
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

private val nothing = Cargo()

private fun Party.carrying(cargo: Cargo?) = copy(cargo = cargo)

private fun Fight.units(side: Side, type: UnitType) = (squads(side) + cargo(side)).filter { it.card.type == type }

private fun Fight.left(side: Side, type: UnitType) = units(side, type).sumOf { it.standing }

private fun Fight.removed(side: Side, type: UnitType) = units(side, type).sumOf { it.removed }

/** [party] attacks one cruiser, which is destroyed after [losses] of its own. */
private fun won(party: Party, vararg losses: UnitType, against: Party = party(Cruiser to 1).carrying(nothing)): Fight {
    val start = checkNotNull(Matchup(attacker = party, defender = against).fight(catalog, seed = 1))
    val hurt = losses.fold(start) { fight, type ->
        val ship = fight.squads(Attacker).filter { it.card.type == type }.flatMap { it.ships }.first { it.stands }
        fight.play(Play.Destroy(Attacker, setOf(ship.id)))
    }
    return hurt.play(Play.Destroy(Defender, hurt.standing(Defender).map { it.id }.toSet()))
}

private fun Fight.choose(ships: Collection<Int>) =
    perform(FightCommand.Choose(moment, Attacker, Aftermath.Capacity, ships.toSet()))

class CapacityTest {
    @Test
    fun `check 11, fighters without a carrier are removed at the end, unless a space dock is there`() {
        val fleet = party(Cruiser to 1, Fighter to 3)
        val over = won(fleet.carrying(nothing))
        assertEquals(Ending.Won(Attacker), over.ending)
        assertNull(over.step, "fighters are all alike")
        assertEquals(3, over.removed(Attacker, Fighter))
        assertEquals(0, over.units(Attacker, Fighter).single().lost, "removed is not destroyed")
        assertEquals(1, over.left(Attacker, Cruiser))

        val docked = won(fleet.carrying(Cargo(spaceDock = true)))
        assertEquals(3, docked.left(Attacker, Fighter))
        val four = won(party(Cruiser to 1, Fighter to 4).carrying(Cargo(spaceDock = true)))
        assertEquals(1, four.removed(Attacker, Fighter))
    }

    @Test
    fun `a Corsair carries two, where Cruiser II carries one`() {
        val cruiser = party(Cruiser to 1, Fighter to 2).of("mentak").upgraded(Cruiser).carrying(nothing)
        assertEquals(1, won(cruiser).removed(Attacker, Fighter))
        assertEquals(0, won(cruiser.using("mentakbt")).removed(Attacker, Fighter))
    }

    @Test
    fun `what nobody entered is not claimed`() {
        val over = won(party(Cruiser to 1, Fighter to 3))
        assertEquals(3, over.left(Attacker, Fighter))
        assertFalse(over.hold(Attacker).isKnown)
        assertEquals(3, over.hold(Attacker).over)
        assertEquals(listOf(Attacker), over.holdsToCheck())
        // A carrier that is gone may have had ground forces on board.
        assertEquals(listOf(Attacker), won(party(Cruiser to 1, Carrier to 1), Carrier).holdsToCheck())
        assertEquals(emptyList(), won(party(Cruiser to 1, Carrier to 1, Fighter to 4)).holdsToCheck())
        assertEquals(emptyList(), won(party(Cruiser to 1, Fighter to 3).carrying(nothing)).holdsToCheck())
    }

    @Test
    fun `a side that lost every ship has no room to check`() {
        val over = won(party(Cruiser to 1), against = party(Carrier to 1, Fighter to 2))
        assertEquals(emptyList(), over.holdsToCheck())
    }

    @Test
    fun `fighters outlive their carrier until the end, and can win alone and then be lost`() {
        val over = won(party(Carrier to 1, Fighter to 2).carrying(nothing), Carrier)
        assertEquals(Ending.Won(Attacker), over.ending)
        assertEquals(2, over.removed(Attacker, Fighter))
        assertTrue(over.standing(Attacker).isEmpty())
    }

    @Test
    fun `upgraded fighters stay and take no room`() {
        val fleet = party(Dreadnought to 1, Fighter to 3).copy(upgraded = setOf(Fighter), cargo = Cargo(infantry = 1))
        val over = won(fleet)
        assertEquals(3, over.left(Attacker, Fighter))
        assertEquals(1, over.left(Attacker, Infantry))
    }

    @Test
    fun `the owner chooses between fighters and ground forces`() {
        val fleet = party(Dreadnought to 1, Carrier to 1, Fighter to 2).of("sol")
            .carrying(Cargo(infantry = 2, mechs = 1))
        val over = won(fleet, Carrier)
        assertEquals(Ending.Won(Attacker), over.ending)
        assertEquals(FightStep.Choose(Attacker, Aftermath.Capacity, Attacker, ships = 4), over.step)
        assertEquals(5, over.choosable().size)
        val fighters = over.units(Attacker, Fighter).single().ships.map { it.id }
        val infantry = over.units(Attacker, Infantry).single().ships.map { it.id }
        val mech = over.units(Attacker, Mech).single().ships.map { it.id }
        assertEquals((fighters + infantry).toSet(), over.suggestedChoice())
        assertEquals(over, over.choose(fighters), "too few")
        val after = over.choose(fighters + mech + infantry.take(1))
        assertNull(after.step)
        assertEquals(Ending.Won(Attacker), after.ending)
        assertEquals(1, after.left(Attacker, Infantry))
        assertEquals(1, after.removed(Attacker, Mech))
        assertEquals(after, after.choose(fighters + mech + infantry.take(1)))

        // Reaching back opens it all again.
        val back = after.play(Play.Add(Defender, catalog.arrivals(after, Defender).first { it.type == Cruiser }))
        assertNull(back.ending)
        assertEquals(1 + 2 + 2, listOf(Mech, Infantry, Fighter).sumOf { back.left(Attacker, it) })
    }

    @Test
    fun `a dock spares fighters but no ground forces`() {
        val fleet = party(Dreadnought to 1, Carrier to 1, Fighter to 4)
            .carrying(Cargo(infantry = 3, spaceDock = true))
        val over = won(fleet, Carrier)
        assertEquals(3, (over.step as FightStep.Choose).ships)
        val fighters = over.units(Attacker, Fighter).single().ships.map { it.id }
        val infantry = over.units(Attacker, Infantry).single().ships.map { it.id }
        assertFalse(over.acceptsChoice((fighters.take(2) + infantry.take(1)).toSet()))
        assertTrue(over.acceptsChoice((fighters.take(1) + infantry.take(2)).toSet()))
        assertTrue(over.acceptsChoice(infantry.toSet()))
        assertTrue(over.acceptsChoice(over.suggestedChoice()))
    }

    @Test
    fun `factions have other docks`() {
        fun left(faction: String, fleet: Party, vararg upgraded: UnitType) =
            won(fleet.of(faction).copy(upgraded = upgraded.toSet()))
        val swarm = party(Cruiser to 1, Fighter to 13).carrying(Cargo(infantry = 1, spaceDock = true))
        assertEquals(6, left("cabal", swarm).left(Attacker, Fighter))
        assertEquals(12, left("cabal", swarm, SpaceDock).left(Attacker, Fighter))
        assertEquals(0, left("cabal", swarm).left(Attacker, Infantry))
        // The floating one carries either.
        val saar = left("saar", party(Cruiser to 1).carrying(Cargo(infantry = 6, spaceDock = true)))
        assertEquals(4, saar.left(Attacker, Infantry))
    }

    @Test
    fun `the loser's ground forces go with the ships, and those of both when nobody is left`() {
        val foe = party(Carrier to 1).carrying(Cargo(infantry = 2))
        val over = won(party(Carrier to 1).carrying(Cargo(infantry = 3)), against = foe)
        assertEquals(2, over.removed(Defender, Infantry))
        assertEquals(3, over.left(Attacker, Infantry))
        val both = over.play(Play.Destroy(Attacker, over.standing(Attacker).map { it.id }.toSet()))
        assertEquals(Ending.BothGone, both.ending)
        assertEquals(3, both.removed(Attacker, Infantry))
    }

    @Test
    fun `who retreats takes what the ships carry and leaves the dock and the rest`() {
        val fleet = party(Dreadnought to 2, Fighter to 4).copy(cargo = Cargo(spaceDock = true), bonus = -20)
        val start = checkNotNull(
            Matchup(attacker = party(Cruiser to 1, Fighter to 1).copy(cargo = nothing), defender = fleet)
                .fight(catalog, seed = 1),
        )
        val leaving = start.perform(FightCommand.Announce(start.moment, Defender, leaves = true)).playOneRound()
        assertEquals(Ending.Retreated(Defender), leaving.ending)
        val lost = leaving.units(Defender, Fighter).single().lost
        assertEquals(4 - lost - 2, leaving.removed(Defender, Fighter))
        assertEquals(1, leaving.removed(Attacker, Fighter), "the one who stays is looked at too")
    }

    @Test
    fun `a battle called off is looked at too, one without an end is not`() {
        val fleet = party(Cruiser to 1, Fighter to 2).carrying(nothing)
        val start = checkNotNull(Matchup(attacker = fleet, defender = fleet).fight(catalog, seed = 1))
        val off = start.play(Play.Draw(Attacker))
        assertEquals(listOf(2, 2), Side.entries.map { off.removed(it, Fighter) })
        val harmless = fleet.copy(bonus = -10)
        val stuck = checkNotNull(Matchup(attacker = harmless, defender = harmless).fight(catalog, seed = 1))
        assertEquals(Ending.Stalemate, stuck.ending)
        assertEquals(2, stuck.left(Attacker, Fighter))
    }

    @Test
    fun `carried ground forces do not fight`() {
        val fleet = party(Carrier to 1).carrying(Cargo(infantry = 4))
        val start = checkNotNull(Matchup(attacker = fleet, defender = party(Cruiser to 1)).fight(catalog, seed = 1))
        assertEquals(1, start.dice(Attacker).size)
        assertEquals(1, start.room(Attacker))
        assertEquals(1, start.standing(Attacker).size)
        assertEquals(listOf(Carrier), start.squads(Attacker).map { it.card.type })
    }
}
