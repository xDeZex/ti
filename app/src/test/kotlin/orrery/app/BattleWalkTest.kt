package orrery.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.SharedCourse
import orrery.app.ui.combat.choosing
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.holding
import orrery.app.ui.combat.naming
import orrery.app.ui.combat.playing
import orrery.app.ui.combat.rolling
import orrery.app.ui.combat.shared
import orrery.app.ui.combat.taking
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.arrivals
import orrery.combat.choices
import orrery.combat.combatFactions
import orrery.combat.fight
import orrery.combat.standing
import orrery.combat.suggestedChoice
import orrery.store.BattleFile
import orrery.testkit.CATALOG

/** Random ground battles, played with everything a screen offers: killed and started again, and sent on, at every tap. */
class BattleWalkTest {
    private val files = FakeFileSystem().also { it.createDirectories("/files".toPath()) }

    private fun combatants() = Combatants(
        BattleFile(files, "/files/battle.json".toPath()),
        BattleFile(files, "/files/sides.json".toPath()),
        BattleFile(files, "/files/aside.json".toPath()),
    )

    @Test
    fun `every step of a ground battle survives a restart and the way to another device`() {
        for (battle in 0 until 40) {
            val random = Random(battle)
            var course = begunGround(random)
            var other: Course? = null
            val here = combatants()
            here.play(null, course)
            repeat(60) { tap ->
                course = course.tap(random)
                val where = "battle $battle tap $tap ${course.now.matchup} ${course.now.step}"
                here.play(null, course)
                val back = checkNotNull(combatants().battle(null)) { where }
                assertEquals(course.now, back.now, where)
                assertEquals(course.canStepBack, back.canStepBack, where)
                assertEquals(course.fast, back.fast, where)
                course.shared()?.let { sent ->
                    val wire = courseJson.encodeToString(SharedCourse.serializer(), sent)
                    val read = courseJson.decodeFromString(SharedCourse.serializer(), wire).course(CATALOG, other)
                    assertEquals(course.now, read.now, where)
                    assertTrue(sent.isWithinLimits(CATALOG), where)
                    other = read
                }
            }
        }
    }
}

private val GROUND = listOf(
    UnitType.Infantry,
    UnitType.Mech,
    UnitType.Pds,
    UnitType.SpaceDock,
    UnitType.WarSun,
    UnitType.Dreadnought,
    UnitType.Flagship,
)

private fun randomGround(random: Random): Matchup {
    val factions = CATALOG.combatFactions().keys.toList()
    fun party(side: Side): Party {
        val faction = factions.random(random).takeIf { random.nextInt(8) > 0 }
        val counts = GROUND.associateWith { type ->
            when (type) {
                UnitType.Infantry -> 1 + random.nextInt(6)
                else -> random.nextInt(3).coerceAtMost(if (type == UnitType.Flagship) 1 else 2)
            }
        }.filterValues { it > 0 }
        val chosen = CATALOG.choices(Battlefield.Ground, side, faction).filter { random.nextInt(3) == 0 }.map { it.id }
        return Party(
            faction,
            counts,
            upgraded = setOf(UnitType.Infantry, UnitType.Pds, UnitType.Dreadnought).filter {
                random.nextBoolean()
            }.toSet(),
            modifiers = chosen.toSet(),
            damaged = if (random.nextInt(4) == 0) mapOf(UnitType.Mech to 1) else emptyMap(),
        )
    }
    return Matchup(Battlefield.Ground, party(Side.Attacker), party(Side.Defender))
}

/** One tap on the battle's screen. */
private fun Course.tap(random: Random): Course {
    val fight = now
    val step = fight.step
    val roll = random.nextInt(20)
    fun some(side: Side) = fight.standing(side).map { it.id }.filter { random.nextInt(3) == 0 }.toSet()
    return when {
        roll == 0 -> stepBack()

        roll == 1 -> again(random.nextLong())

        roll == 2 -> copy(fast = !fast)

        roll < 8 -> {
            val on = Side.entries.random(random)
            val play = when (random.nextInt(14)) {
                0 -> Play.Bonus(on, 1, setOf(RollType.entries.random(random)), wholeBattle = random.nextBoolean())
                1 -> Play.Reroll(on, setOf(0))
                2 -> Play.ChangeDie(on, 0, 1)
                3 -> Play.CancelHits(on, 1)
                4 -> Play.AddHits(on, 1 + random.nextInt(3))
                5 -> Play.Destroy(on, some(on))
                6 -> Play.Damage(on, some(on))
                7 -> Play.Repair(on, some(on))
                8 -> CATALOG.arrivals(fight, on).randomOrNull(random)?.let { Play.Add(on, it, 1) } ?: Play.HoldFire(on)
                9 -> Play.Remove(on, some(on))
                10 -> Play.HoldFire(on)
                11 -> Play.FreeRoll(on, 2, 6)
                12 -> Play.ExtraDie(on, fight.standing(on).firstOrNull()?.id ?: 0)
                else -> if (random.nextInt(4) == 0) Play.Draw(on) else Play.AddHits(on, 1)
            }
            act(fight.playing(Side.entries.random(random), play))
        }

        roll == 8 && fight.plays.isNotEmpty() -> act(fight.naming(random.nextInt(fight.plays.size), "Card"))

        step is FightStep.Roll ->
            if (step.roll.let { it != RollType.Combat } && random.nextBoolean()) {
                act(fight.holding(step))
            } else if (fast && step.roll == RollType.Combat) {
                rollRound()
            } else {
                act(fight.rolling(step))
            }

        step is FightStep.TakeHits -> act(fight.taking(step, fight.suggestion()))

        step is FightStep.Choose -> act(fight.choosing(step, fight.suggestedChoice()))

        else -> if (random.nextBoolean()) stepBack() else again(random.nextLong())
    }
}

private fun begunGround(random: Random): Course {
    while (true) randomGround(random).fight(CATALOG, random.nextLong())?.let { return Course(it) }
}
