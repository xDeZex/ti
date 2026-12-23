package orrery.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.serialization.json.Json
import orrery.catalog.UnitType.Cruiser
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
        is FightStep.Roll -> FightCommand.Roll(round, due.side, due.roll)
        is FightStep.TakeHits -> FightCommand.Take(round, due.side, suggestion(), plays.size)
        is FightStep.Choose -> FightCommand.Choose(round, due.side, suggestedChoice(), plays.size)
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
    fun `a command does nothing twice, out of turn or in another round`() {
        val roll = FightCommand.Roll(1, Attacker)
        val rolled = start.perform(roll)
        assertNotEquals(start, rolled)
        assertEquals(rolled, rolled.perform(roll))
        assertEquals(start, start.perform(FightCommand.Roll(1, Defender)))
        assertEquals(start, start.perform(FightCommand.Roll(2, Attacker)))
        assertEquals(start, start.perform(FightCommand.Take(1, Attacker, Losses(), seen = 0)))
    }

    @Test
    fun `each side speaks for its own retreat`() {
        val leaving = start.perform(FightCommand.Announce(1, Defender, leaves = true))
        assertEquals(Defender, leaving.retreating)
        assertEquals(leaving, leaving.perform(FightCommand.Announce(1, Attacker, leaves = false)))
        assertEquals(leaving, leaving.perform(FightCommand.Announce(1, Attacker, leaves = true)))
        assertEquals(start, leaving.perform(FightCommand.Announce(1, Defender, leaves = false)))
    }
}
