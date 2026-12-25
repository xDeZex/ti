package orrery.combat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import orrery.catalog.RollType.AntiFighterBarrage
import orrery.catalog.UnitType.Cruiser
import orrery.catalog.UnitType.Destroyer
import orrery.catalog.UnitType.Dreadnought
import orrery.catalog.UnitType.Fighter
import orrery.combat.Side.Attacker
import orrery.combat.Side.Defender

class OutcomesTest {
    private fun Fight.told() = barrageOutcome(Defender)

    /** Four barrage dice, all of which hit, against one fighter. */
    private fun fourHits(): Fight {
        val start = fight(party(Destroyer to 2), party(Cruiser to 4, Fighter to 1))
        return start.play(Play.Bonus(Attacker, 10, rolls = setOf(AntiFighterBarrage))).roll()
    }

    @Test
    fun `a barrage has come to something once it is settled, and until the next roll`() {
        assertNull(fight(party(Destroyer to 2), party(Fighter to 1)).told())
        assertEquals(BarrageOutcome(hits = 4, fighters = 1, damaged = emptySet(), lost = 3), fourHits().told())
        assertNull(fourHits().barrageOutcome(Attacker), "nobody shot at it")
        assertNull(fourHits().roll().told())
    }

    @Test
    fun `while its owner chooses what a barrage damages none of its hits is lost`() {
        val fleet = party(Destroyer to 2).of("argent").upgraded(Destroyer)
        val start = fight(fleet, party(Dreadnought to 7, Fighter to 1))
        val rolled = start.play(Play.Bonus(Attacker, 10, rolls = setOf(AntiFighterBarrage))).roll()
        assertEquals(BarrageOutcome(hits = 6, fighters = 1, damaged = emptySet(), lost = 0), rolled.told())
        val chosen = rolled.next()
        assertEquals(5, chosen.told()?.damaged?.size)
        assertEquals(0, chosen.told()?.lost)
    }

    @Test
    fun `what is told of a barrage and what the hits are settled by agree while no card adds hits`() {
        var compared = 0
        for (seed in 1..400) {
            val random = Random(seed)
            fun fleet() = party(
                Destroyer to 1 + random.nextInt(2),
                Dreadnought to random.nextInt(3),
                Fighter to random.nextInt(4),
            ).let { if (random.nextInt(3) == 0) it.of("argent").upgraded(Destroyer) else it }
            var now = fight(fleet(), fleet(), seed.toLong())
            repeat(12) {
                val on = Side.entries.random(random)
                val play = when (random.nextInt(6)) {
                    0, 1 -> Play.CancelHits(on, 1 + random.nextInt(3))
                    2 -> Play.Reroll(on, setOf(0))
                    3 -> Play.ChangeDie(on, 0, 3)
                    else -> null
                }
                val isBarrage = (now.step as? FightStep.Roll)?.roll == AntiFighterBarrage
                now = when {
                    play != null && now.fits(play) -> now.play(play)
                    isBarrage || now.step is FightStep.Choose -> now.next()
                    else -> now
                }
                for (side in Side.entries) {
                    val told = now.barrageOutcome(side) ?: continue
                    compared++
                    assertEquals(now.barrageOn(side), told.hits, "seed $seed: ${now.exchange.replies}")
                }
            }
        }
        assertTrue(compared > 1000, "$compared")
    }

    @Test
    fun `a card that cancels hits answers those added by another first, and is told as if it answered the barrage`() {
        val now = fourHits().play(Play.AddHits(Defender, 2)).play(Play.CancelHits(Defender, 2))
        assertEquals(4, now.barrageOn(Defender))
        assertEquals(2, now.told()?.hits)
    }

    @Test
    fun `hits that were cancelled, added and doubled are told apart`() {
        val start = fight(party(Cruiser to 3).sure(), party(Cruiser to 5).hopeless())
        assertNull(start.hitChanges(Attacker))
        val rolled = start.roll().roll()
        assertEquals(HitChanges(cancelled = 0, added = 0, isDoubled = false), rolled.hitChanges(Attacker))
        val changed = rolled.play(Play.AddHits(Defender, 1)).play(Play.CancelHits(Defender, 2))
        assertEquals(HitChanges(cancelled = 2, added = 1, isDoubled = false), changed.hitChanges(Attacker))
        assertEquals(HitChanges(cancelled = 0, added = 0, isDoubled = false), changed.hitChanges(Defender))
    }
}
