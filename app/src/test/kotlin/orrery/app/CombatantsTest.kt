package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Path.Companion.toPath
import orrery.app.ui.combat.Course
import orrery.catalog.UnitType
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.game.GameId
import orrery.store.BattleFile
import orrery.testkit.CATALOG
import orrery.testkit.FlakyFileSystem

/** The battle over the end of the process. Every [start] is a new one. */
class CombatantsTest {
    private val device = Device()
    private val path = "/files/battle.json".toPath()
    private val gameA = GameId("a")
    private val gameB = GameId("b")

    private val fleets = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
    )

    private val disk = FlakyFileSystem(device.fileSystem)

    private fun start() = Combatants(BattleFile(disk, path))

    /** The battle on the screen as a new process finds it. */
    private fun Combatants.assertKept(game: GameId? = null): Course {
        val here = assertNotNull(battle(game))
        val there = assertNotNull(start().battle(game))
        assertEquals(here.now, there.now)
        assertEquals(here.canStepBack, there.canStepBack)
        assertEquals(here.stepBack().now, there.stepBack().now)
        assertEquals(matchup(game), start().matchup(game))
        return there
    }

    private fun Combatants.begin(game: GameId? = null, seed: Long = 1) {
        choose(game, fleets)
        play(game, Course(checkNotNull(fleets.fight(CATALOG, seed))))
    }

    private fun Combatants.act(game: GameId? = null, act: (Course) -> Course) =
        play(game, act(checkNotNull(battle(game))))

    private fun Course.roll() = act(FightCommand.Roll(now.moment, (now.step as FightStep.Roll).side))

    @Test
    fun `a killed battle goes on after a roll, while hits are owed, after a step back and after a start over`() {
        val combat = start()
        combat.begin()
        combat.assertKept()

        combat.act { it.roll() }
        assertTrue(combat.assertKept().canStepBack)

        // The first seed whose first round has hits to take.
        val seed = (1L..500L).first { seed ->
            Course(checkNotNull(fleets.fight(CATALOG, seed))).rollRound().now.step is FightStep.TakeHits
        }
        combat.begin(seed = seed)
        combat.act { it.roll() }
        combat.act { it.roll() }
        assertTrue(combat.assertKept().now.step is FightStep.TakeHits)

        combat.act { it.stepBack() }
        assertEquals(1, combat.assertKept().now.salvos.size)

        combat.act { it.again(seed = 77) }
        assertTrue(combat.assertKept().now.salvos.isEmpty())
        assertEquals(1, start().battle(null)?.stepBack()?.now?.salvos?.size)
    }

    @Test
    fun `sides changed on the odds during a battle are kept with it`() {
        val combat = start()
        combat.begin()
        val changed = fleets.swapped()
        combat.choose(null, changed)
        assertEquals(changed, start().matchup(null))
        assertEquals(fleets, combat.assertKept().now.matchup)
    }

    @Test
    fun `a battle is only in the game it began in, and one from home in none`() {
        val combat = start()
        combat.begin(gameA)
        for (each in listOf(combat, start())) {
            assertNotNull(each.battle(gameA))
            assertNull(each.battle(gameB))
            assertNull(each.battle(null))
            assertEquals(Matchup(), each.matchup(gameB))
        }
        // The odds of another game leave it alone.
        combat.choose(gameB, fleets.swapped())
        combat.assertKept(gameA)

        combat.begin(null)
        combat.assertKept(null)
        assertNull(start().battle(gameA))
    }

    @Test
    fun `a battle that is done is gone, and its file with it`() {
        val combat = start()
        combat.begin()
        combat.done()
        assertNull(combat.battle(null))
        assertNull(start().battle(null))
        assertTrue(!device.fileSystem.exists(path))
    }

    @Test
    fun `a broken file is no battle, and the next one is kept`() {
        start().begin()
        val whole = device.fileSystem.read(path) { readUtf8() }
        for (broken in listOf("", "{", "[]", "{}", whole.dropLast(20), whole.replace("\"now\"", "\"then\""))) {
            device.fileSystem.write(path) { writeUtf8(broken) }
            assertNull(start().battle(null), broken)
        }
        start().begin()
        assertNotNull(start().battle(null))
    }

    /** The files are as the app 0.162 wrote them: it had no version in them, and much of a battle was not there yet. */
    @Test
    fun `a battle saved by an app that fought another way is dropped whole, and the next one is kept`() {
        for (name in listOf("begun", "hits", "over")) {
            val old = checkNotNull(javaClass.getResource("/battle/0.162-$name.json")).readText()
            device.fileSystem.createDirectories(checkNotNull(path.parent))
            device.fileSystem.write(path) { writeUtf8(old) }
            val combat = start()
            assertNull(combat.battle(null), name)
            assertEquals(Matchup(), combat.matchup(null), name)
            combat.begin()
            combat.assertKept()
        }
        val now = device.fileSystem.read(path) { readUtf8() }
        val version = Regex("\"version\":(\\d+)").find(now)?.groupValues?.get(1)?.toInt()
        for (other in listOf(checkNotNull(version) - 1, version + 1)) {
            val changed = now.replace("\"version\":$version", "\"version\":$other")
            device.fileSystem.write(path) { writeUtf8(changed) }
            assertNull(start().battle(null), "version $other")
        }
    }

    @Test
    fun `a battle that cannot be saved is played on, and the next act saves it`() {
        val combat = start()
        combat.begin()
        disk.failNextWrite = true
        combat.act { it.roll() }
        assertEquals(1, combat.battle(null)?.now?.salvos?.size)
        assertEquals(0, start().battle(null)?.now?.salvos?.size)

        combat.act { it.stepBack().roll() }
        combat.assertKept()
    }
}
