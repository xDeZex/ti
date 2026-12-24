package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.serialization.json.Json
import orrery.catalog.RollType
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

class FightCommandTest {
    private val start = checkNotNull(
        Matchup(
            attacker = party(Dreadnought to 2, Fighter to 3).of("sardakk").copy(reroll = true),
            defender = party(Cruiser to 3, Fighter to 2),
        ).fight(catalog, seed = 7),
    )

    private fun Fight.fitting(): FightCommand = when (val due = checkNotNull(step)) {
        is FightStep.Roll -> FightCommand.Roll(moment, due.side, due.roll)
        is FightStep.TakeHits -> FightCommand.Take(moment, due.side, suggestion())
        is FightStep.Choose -> FightCommand.Choose(moment, due.side, due.effect, suggestedChoice())
        is FightStep.Settle, is FightStep.Window -> error("never waited for")
    }

    private inline fun <reified T> T.sent(): T = Json.decodeFromString(Json.encodeToString(this))

    @Test
    fun `another device that gets the start and the commands has the same battle at every step`() {
        var here = start
        var there = start.sent()
        while (here.ending == null) {
            val command = here.fitting()
            here = here.perform(command)
            there = there.perform(command.sent())
            assertEquals(here, there)
            assertEquals(here, here.sent())
        }
    }

    @Test
    fun `a command does nothing twice, out of turn or at another moment`() {
        val roll = FightCommand.Roll(0, Attacker)
        val rolled = start.perform(roll)
        assertNotEquals(start, rolled)
        assertEquals(rolled, rolled.perform(roll))
        assertEquals(start, start.perform(FightCommand.Roll(0, Defender)))
        assertEquals(start, start.perform(FightCommand.Roll(1, Attacker)))
        assertEquals(start, start.perform(FightCommand.Take(0, Attacker, Losses())))
    }

    @Test
    fun `each side speaks for its own retreat`() {
        val leaving = start.perform(FightCommand.Announce(0, Defender, leaves = true))
        assertEquals(Defender, leaving.retreating)
        assertEquals(leaving, leaving.perform(FightCommand.Announce(1, Attacker, leaves = false)))
        assertEquals(leaving, leaving.perform(FightCommand.Announce(1, Attacker, leaves = true)))
        val stays = leaving.perform(FightCommand.Announce(1, Defender, leaves = false))
        assertEquals(start.copy(moment = 2), stays)
        assertEquals(stays, stays.perform(FightCommand.Announce(2, Defender, leaves = false)), "it stays already")
    }

    @Test
    fun `a play for the last dice that comes after a new roll leaves the new ones alone`() {
        val rolled = fight(party(Cruiser to 2).sure(), party(Cruiser to 6).hopeless()).roll().roll()
        val next = rolled.take(rolled.suggestion())
        assertEquals(2, next.round)
        val again = next.perform(FightCommand.Roll(next.moment, Attacker))
        for (play in listOf(Play.Reroll(Attacker, setOf(0)), Play.CancelHits(Defender, 2))) {
            val late = FightCommand.Play(next.moment, Defender, play)
            assertNotEquals(next, next.perform(late))
            assertEquals(again, again.perform(late))
        }
    }

    @Test
    fun `a retreat that arrives twice does not undo the card that stopped it`() {
        val leave = FightCommand.Announce(0, Defender, leaves = true)
        val blocked = start.perform(leave).play(Play.Retreat(Defender, leaves = false))
        assertEquals(null, blocked.retreating)
        assertEquals(blocked, blocked.perform(leave))
    }

    @Test
    fun `a choice for one effect settles no other`() {
        val argent = party(Destroyer to 2, Dreadnought to 2).of("argent").using("da")
            .copy(upgraded = setOf(Destroyer), damaged = mapOf(Dreadnought to 2))
        val due = fight(argent, party(Dreadnought to 3).hopeless())
            .play(Play.Bonus(Attacker, 10, setOf(RollType.AntiFighterBarrage)))
            .roll().play(Play.CancelHits(Defender, 5))
        val raid = FightCommand.Choose(due.moment, Attacker, Aftermath.Raid, setOf(due.choosable().first().id))
        val repair = generateSequence(due.perform(raid)) { it.next() }.first { it.step is FightStep.Choose }
        assertEquals(Aftermath.Repair, (repair.step as FightStep.Choose).effect)
        assertEquals(repair, repair.perform(raid))
        val ships = repair.suggestedChoice()
        assertEquals(repair, repair.perform(FightCommand.Choose(repair.moment, Attacker, Aftermath.Raid, ships)))
        assertNotEquals(repair, repair.perform(FightCommand.Choose(repair.moment, Attacker, Aftermath.Repair, ships)))
    }
}
