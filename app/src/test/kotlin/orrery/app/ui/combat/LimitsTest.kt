package orrery.app.ui.combat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Cargo
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.MOST_AT_ONCE
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.card
import orrery.combat.fight
import orrery.testkit.CATALOG

/** What other devices are asked to play from the start (Limits.kt). */
class LimitsTest {
    /** The flagship of Winnu has a die for each ship opposite, so no fleets have more dice. */
    private val largest = Party(
        FactionId("winnu"),
        counts = UnitType.entries.associateWith { it.most },
        cargo = Cargo(MOST_AT_ONCE, MOST_AT_ONCE, spaceDock = true),
    ).let { Matchup(attacker = it, defender = it) }

    private val start: Fight = assertNotNull(largest.fight(CATALOG, seed = 1))

    private fun commands(vararg commands: FightCommand) = CourseAct.Commands(commands.toList())

    /** So many fights of one roll each, one after the other. */
    private fun rolls(count: Int): List<CourseAct> = (1..count).flatMap { seed ->
        val due = start.step as FightStep.Roll
        listOf(CourseAct.StartOver(seed.toLong()), commands(FightCommand.Roll(start.moment, due.side, due.roll)))
    }

    private fun sent(acts: List<CourseAct>) = assertNotNull(Course(start, acts).shared())

    @Test
    fun `whatever fleets the steppers let somebody enter can be fought together`() {
        assertTrue(largest.isWithinLimits())
        assertTrue(sent(rolls(10)).isWithinLimits(CATALOG))
        for (type in UnitType.entries) {
            assertFalse(largest.copy(attacker = largest.attacker.with(type, type.most + 1)).isWithinLimits())
        }
    }

    @Test
    fun `what would keep the others busy is refused before any of it is played`() {
        val crowd = Party(FactionId("winnu"), UnitType.entries.associateWith { 1_000 })
        val ship = assertNotNull(CATALOG.card(largest.attacker, UnitType.Fighter, Battlefield.Space))
        val join = Play.Add(Side.Attacker, ship, MOST_AT_ONCE)
        val bodies = listOf(
            SharedCourse(Matchup(attacker = crowd, defender = crowd), 1, rolls(1_000), "0.0"),
            SharedCourse(largest, 1, rolls(20_000), "0.0"),
            SharedCourse(largest, 1, rolls(150), "0.0"),
            SharedCourse(largest, 1, List(1_000_000) { CourseAct.StartOver(it.toLong()) }, "0.0"),
            SharedCourse(largest, 1, listOf(CourseAct.Commands(List(100_000) { roll })), "0.0"),
            SharedCourse(largest, 1, List(4) { commands(FightCommand.Play(it, Side.Attacker, join)) }, "0.0"),
        )
        for (body in bodies) {
            val time = measureTime { assertFailsWith<IllegalArgumentException> { body.course(CATALOG, before = null) } }
            assertTrue(time < 1.seconds, "$time")
        }
    }

    private val roll = FightCommand.Roll(0, Side.Attacker)

    /** Without a cannon or a barrage, so that all of them roll at once. */
    private val quick = largest.attacker.let { it.copy(counts = it.counts - UnitType.Pds - UnitType.Destroyer) }
        .let { Matchup(attacker = it, defender = it) }

    /** Fights of two rolls each, one after the other, as many as there may be if [others] come behind them. */
    private fun fights(others: Int): List<CourseAct> {
        var all = emptyList<CourseAct>()
        val start = assertNotNull(quick.fight(CATALOG, seed = 1))
        for (seed in 1L..100L) {
            val next = all + CourseAct.StartOver(seed) + commands(FightCommand.Roll(start.moment, Side.Attacker)) +
                commands(FightCommand.Roll(start.moment + 1, Side.Defender))
            if (next.size + others > 200 || !isWithinLimits(CATALOG, quick, next)) break
            all = next
        }
        return all
    }

    @Test
    fun `the worst that is taken is played soon, and in little room`() {
        val begun = assertNotNull(quick.fight(CATALOG, seed = 1))

        /** Behind as many fights as leave room for them, so many plays on the last one. */
        fun plays(play: (Fight, Int) -> Play): List<CourseAct> {
            val before = fights(others = PLAYS)
            var fight = Course(begun, before).now
            return before + List(PLAYS) { place ->
                val command = FightCommand.Play(fight.moment, Side.Attacker, play(fight, place))
                fight = fight.perform(command)
                commands(command)
            }
        }
        val worst = listOf(
            fights(others = 0),
            plays { _, place -> Play.Bonus(Side.Attacker, if (place % 2 == 0) 1 else -1) },
            plays { fight, _ ->
                Play.Reroll(Side.Attacker, fight.salvos.last { it.side == Side.Attacker }.dice.indices.toSet())
            },
            plays { _, _ -> Play.AddHits(Side.Defender, 1) },
            plays { fight, place ->
                val able = fight.squads(Side.Defender).filter { it.card.abilities.sustainDamage }.flatMap { it.ships }
                val ships = able.map { it.id }.toSet()
                if (place % 2 == 0) Play.Damage(Side.Defender, ships) else Play.Repair(Side.Defender, ships)
            },
        )
        for (acts in worst) {
            val body = assertNotNull(Course(begun, acts).shared())
            assertTrue(body.isWithinLimits(CATALOG))
            var course: Course? = null
            val time = measureTime {
                // A stack much smaller than any that Android gives.
                Thread(null, { course = body.course(CATALOG, before = null) }, "small", 256 * 1024).run {
                    start()
                    join()
                }
            }
            assertEquals(Course(begun, acts).now, assertNotNull(course).now)
            // Some tenths of a second at the very most on a desktop. The rest is for one that is busy.
            assertTrue(time < 5.seconds, "$time")
        }
    }

    private companion object {
        const val PLAYS = 170
    }
}
