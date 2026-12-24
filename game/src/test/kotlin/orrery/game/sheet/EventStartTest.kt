package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.game.SeatId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script

/** What a galactic event gives the seats before the first turn. */
class EventStartTest {
    /** Anna plays Sol, Ben plays Naalu, Cleo plays Muaat. */
    private fun play(event: String, first: String = "sol"): Script {
        val factions = listOf(first, "naalu", "muaat")
        val seats = defaultSeats(3).mapIndexed { index, seat -> seat.copy(faction = FactionId(factions[index])) }
        val ruleset = EDGE_GAME.copy(pok = true, galacticEvents = setOf(GalacticEventId(event)))
        return Script(createGame(seats, ruleset))
    }

    private fun Script.owns(seat: SeatId, tech: String) = state.ownedTechs(seat).any { it.value == tech }

    @Test
    fun `Advent of the War Sun gives everyone War Suns but Muaat`() {
        val play = play("advent_war_sun")
        assertEquals(listOf(true, true, false), listOf(ANNA, BEN, CLEO).map { play.owns(it, "ws") })
    }

    @Test
    fun `Age of Fighters gives everyone their own Fighter II`() {
        val play = play("age_fighters")
        val owned = listOf(ANNA to "ff2", BEN to "ff2", BEN to "hcf2").map { (seat, tech) -> play.owns(seat, tech) }
        assertEquals(listOf(true, false, true), owned)
    }

    @Test
    fun `Cultural Exchange starts with the commanders unlocked`() {
        val commander = play("cultural_exchange").state.leadersOf(ANNA).single { it.kind == LeaderKind.Commander }
        assertEquals(LeaderStatus.Ready, commander.status)
    }

    @Test
    fun `The Firmament and The Obsidian sit Cultural Exchange out`() {
        listOf("firmament", "obsidian").forEach { faction ->
            val state = play("cultural_exchange", first = faction).state
            val commander = state.leadersOf(ANNA).single { it.kind == LeaderKind.Commander }
            assertEquals(LeaderStatus.Locked, commander.status, faction)
        }
    }
}
