package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.ForwardingFileSystem
import okio.Path
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.playing
import orrery.app.ui.combat.taking
import orrery.catalog.UnitType
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.game.GameId
import orrery.store.BattleFile
import orrery.testkit.CATALOG
import orrery.testkit.FlakyFileSystem

/** The battle over the end of the process. Every [start] is a new one. */
class CombatantsTest {
    private val device = Device()
    private val gameA = GameId("a")
    private val gameB = GameId("b")

    private val fleets = Matchup(
        attacker = Party(counts = mapOf(UnitType.Dreadnought to 2)),
        defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
    )

    private val disk = FlakyFileSystem(device.fileSystem)

    private fun start() = Combatants(
        BattleFile(mortal, BATTLE),
        BattleFile(mortal, SIDES),
        BattleFile(mortal, ASIDE),
    )

    private val others = fleets.swapped()

    /** The process ends where it is about to change the battle's own file, once [killing]. */
    private var killing = false

    private class Killed : Error()

    private val mortal = object : ForwardingFileSystem(disk) {
        override fun atomicMove(source: Path, target: Path) {
            if (killing && target == BATTLE) throw Killed()
            super.atomicMove(source, target)
        }

        override fun delete(path: Path, mustExist: Boolean) {
            if (killing && path == BATTLE) throw Killed()
            super.delete(path, mustExist)
        }
    }

    private fun course(matchup: Matchup = fleets, seed: Long = 1) = Course(checkNotNull(matchup.fight(CATALOG, seed)))

    private fun Combatants.fightToTheEnd(game: GameId? = null) {
        while (checkNotNull(battle(game)).now.step != null) {
            act(game) {
                if (it.now.step is FightStep.Roll) it.roll() else it.act(it.now.taking(it.now.suggestion()))
            }
        }
    }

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
        play(game, course(seed = seed))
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
    fun `sides without a battle are there after the process, each game's own and those from home`() {
        val combat = start()
        combat.choose(gameA, fleets)
        combat.choose(null, others)
        assertEquals(fleets, start().matchup(gameA))
        assertEquals(others, start().matchup(null))
        assertEquals(Matchup(), start().matchup(gameB))
    }

    @Test
    fun `sides that cannot be read are empty ones`() {
        start().choose(null, fleets)
        for (broken in listOf("", "{", "{}", "[{}]")) {
            device.fileSystem.write(SIDES) { writeUtf8(broken) }
            assertEquals(Matchup(), start().matchup(null), broken)
        }
    }

    @Test
    fun `sides that cannot be saved are kept in memory`() {
        val combat = start()
        disk.failNextWrite = true
        combat.choose(null, fleets)
        assertEquals(fleets, combat.matchup(null))
        assertEquals(Matchup(), start().matchup(null))

        // The next change saves them.
        combat.choose(null, others)
        assertEquals(others, start().matchup(null))
    }

    @Test
    fun `Done on a battle that is over leaves its game clean sides, also after the process`() {
        val combat = start()
        combat.choose(gameB, others)
        combat.begin(gameA)
        combat.fightToTheEnd(gameA)
        combat.done(gameA)
        for (each in listOf(combat, start())) {
            assertEquals(Matchup(), each.matchup(gameA))
            assertEquals(others, each.matchup(gameB))
        }
    }

    @Test
    fun `Done on a battle that is over keeps the fleets entered since`() {
        val combat = start()
        combat.begin(gameA)
        combat.fightToTheEnd(gameA)
        combat.choose(gameA, others)
        combat.done(gameA)
        for (each in listOf(combat, start())) assertEquals(others, each.matchup(gameA))
    }

    @Test
    fun `leaving a battle that others have put away keeps the fleets entered since`() {
        val combat = start()
        combat.begin(gameA)
        combat.fightToTheEnd(gameA)
        val over = checkNotNull(combat.battle(gameA))
        combat.choose(gameA, others)
        combat.leave(gameA, over)
        assertEquals(others, combat.matchup(gameA))
        combat.choose(gameA, fleets)
        combat.leave(gameA, over)
        assertEquals(Matchup(), combat.matchup(gameA))
    }

    @Test
    fun `a card played in a battle does not keep Done from leaving clean sides`() {
        val combat = start()
        combat.begin()
        combat.act { it.act(it.now.playing(Side.Defender, Play.AddHits(Side.Attacker, 1))) }
        combat.fightToTheEnd()
        assertTrue(checkNotNull(combat.battle(null)).now.plays.isNotEmpty())
        combat.done()
        assertEquals(Matchup(), combat.matchup(null))
    }

    @Test
    fun `a battle put away with Done can be had back, with its sides`() {
        val combat = start()
        combat.begin()
        combat.fightToTheEnd()
        val over = checkNotNull(combat.battle(null))
        combat.done()
        assertEquals(over, combat.setAside(null))
        assertTrue(combat.bringBack(null))
        assertEquals(over, combat.battle(null))
        assertEquals(fleets, combat.matchup(null))
        assertNull(combat.setAside(null))
        combat.assertKept()
    }

    @Test
    fun `a battle that another took the place of can be had back, and so can the other one`() {
        val combat = start()
        combat.begin()
        combat.act { it.roll() }
        val first = checkNotNull(combat.battle(null))
        combat.choose(null, others)
        combat.begin(null, course(others, seed = 2))
        val second = checkNotNull(combat.battle(null))

        assertEquals(first, combat.setAside(null))
        assertTrue(combat.bringBack(null))
        assertEquals(first, combat.battle(null))
        assertEquals(fleets, combat.matchup(null))

        assertEquals(second, combat.setAside(null))
        assertTrue(combat.bringBack(null))
        assertEquals(second, combat.battle(null))
        assertEquals(others, combat.matchup(null))
    }

    @Test
    fun `a battle that one of another game took the place of is had back in its own game`() {
        val combat = start()
        combat.begin(gameA)
        val first = checkNotNull(combat.battle(gameA))
        combat.choose(gameB, others)
        combat.begin(gameB, course(others, seed = 2))

        assertNull(combat.setAside(gameB))
        assertEquals(first, combat.setAside(gameA))
        assertTrue(combat.bringBack(gameA))
        assertEquals(first, combat.battle(gameA))
        assertNotNull(combat.setAside(gameB))
    }

    @Test
    fun `sides entered since that no battle holds stay when the last one is had back`() {
        val combat = start()
        combat.begin()
        combat.fightToTheEnd()
        combat.done()
        combat.choose(null, others)
        assertTrue(combat.bringBack(null))
        assertEquals(others, combat.matchup(null))
    }

    @Test
    fun `a battle put away with Done can be had back after the process, until it is`() {
        val combat = start()
        combat.begin()
        combat.fightToTheEnd()
        val over = checkNotNull(combat.battle(null))
        combat.done()

        val next = start()
        assertEquals(over.now, next.setAside(null)?.now)
        assertTrue(next.bringBack(null))
        assertEquals(over.now, next.assertKept().now)
        assertEquals(fleets, next.matchup(null))
        assertNull(start().setAside(null))
    }

    @Test
    fun `battles that others took the place of are there after the process, each in its own game`() {
        val combat = start()
        combat.begin(gameA)
        combat.act(gameA) { it.roll() }
        val first = checkNotNull(combat.battle(gameA))
        combat.begin(gameB, course(seed = 2))
        val second = checkNotNull(combat.battle(gameB))
        combat.begin(null, course(seed = 3))

        val next = start()
        assertEquals(first.now, next.setAside(gameA)?.now)
        assertEquals(second.now, next.setAside(gameB)?.now)
        assertNull(next.setAside(null))
        assertEquals(first.stepBack().now, next.setAside(gameA)?.stepBack()?.now)
        assertTrue(next.bringBack(gameA))
        assertNull(start().setAside(gameA))
        assertEquals(3, start().setAside(null)?.now?.seed)
        assertEquals(second.now, start().setAside(gameB)?.now)
    }

    private fun killed(act: () -> Unit) {
        killing = true
        assertFailsWith<Killed> { act() }
        killing = false
    }

    @Test
    fun `a kill before the battle's file is changed loses neither it nor the one set aside`() {
        val combat = start()
        combat.begin(seed = 1)
        killed { combat.done() }
        assertEquals(1, start().battle(null)?.now?.seed)
        assertNull(start().setAside(null), "it is on the table")

        killed { start().begin(null, course(seed = 2)) }
        assertEquals(1, start().battle(null)?.now?.seed)
        assertNull(start().setAside(null))

        start().begin(null, course(seed = 2))
        killed { start().begin(null, course(seed = 3)) }
        assertEquals(2, start().battle(null)?.now?.seed)
        assertEquals(1, start().setAside(null)?.now?.seed)

        killed { start().bringBack(null) }
        assertEquals(2, start().battle(null)?.now?.seed)
        assertEquals(1, start().setAside(null)?.now?.seed)
        assertTrue(start().bringBack(null))
        assertEquals(1, start().battle(null)?.now?.seed)
        assertEquals(2, start().setAside(null)?.now?.seed)
    }

    @Test
    fun `a file of battles set aside that cannot be read costs neither the battle nor the sides`() {
        start().begin(seed = 1)
        start().begin(null, course(seed = 2))
        val whole = device.fileSystem.read(ASIDE) { readUtf8() }
        val older = whole.replace("\"version\":$BATTLE_VERSION", "\"version\":${BATTLE_VERSION - 1}")
        for (broken in listOf("", "{", "{}", "[{}]", "[1]", whole.dropLast(20), older)) {
            device.fileSystem.write(ASIDE) { writeUtf8(broken) }
            val combat = start()
            assertNull(combat.setAside(null), broken)
            assertEquals(2, combat.battle(null)?.now?.seed, broken)
            assertEquals(fleets, combat.matchup(null), broken)
        }
        start().begin(null, course(seed = 3))
        assertEquals(2, start().setAside(null)?.now?.seed)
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
        assertTrue(!device.fileSystem.exists(BATTLE))
    }

    @Test
    fun `deleting a game takes its battle with it, from the file and from memory`() {
        val app = device.start(gameOfFactions(), Screen.Combat)
        val id = checkNotNull(app.session.state.value).id
        app.combat.choose(id, fleets)
        app.combat.play(id, course())
        app.combat.begin(id, course(seed = 2))
        app.navigator.home()
        runBlocking { app.delete(id, Dispatchers.Unconfined) }
        assertFalse(app.combat.isElsewhere(null), "nothing is left that cannot be reached")
        assertFalse(device.fileSystem.exists(BATTLE))
        app.restore(id)
        assertNull(app.combat.battle(id))
        assertEquals(Matchup(), app.combat.matchup(id))
        assertEquals(Matchup(), device.start().combat.matchup(id))
        assertNull(app.combat.setAside(id))
        assertNull(device.start().combat.setAside(id))
    }

    @Test
    fun `a broken file is no battle, and the next one is kept`() {
        start().begin()
        val whole = device.fileSystem.read(BATTLE) { readUtf8() }
        for (broken in listOf("", "{", "[]", "{}", whole.dropLast(20), whole.replace("\"now\"", "\"then\""))) {
            device.fileSystem.write(BATTLE) { writeUtf8(broken) }
            assertNull(start().battle(null), broken)
        }
        start().begin()
        assertNotNull(start().battle(null))
    }

    /** The files are as the app 0.162 wrote them: it had no version in them, and much of a battle was not there yet. */
    @Test
    fun `a battle saved by an app that fought another way is dropped whole, and the next one is kept`() {
        // The sides have a file of their own, which outlives the battle.
        var entered = Matchup()
        for (name in listOf("begun", "hits", "over")) {
            val old = checkNotNull(javaClass.getResource("/battle/0.162-$name.json")).readText()
            device.fileSystem.createDirectories(checkNotNull(BATTLE.parent))
            device.fileSystem.write(BATTLE) { writeUtf8(old) }
            val combat = start()
            assertNull(combat.battle(null), name)
            assertEquals(entered, combat.matchup(null), name)
            combat.begin()
            combat.assertKept()
            entered = fleets
        }
        val now = device.fileSystem.read(BATTLE) { readUtf8() }
        val version = Regex("\"version\":(\\d+)").find(now)?.groupValues?.get(1)?.toInt()
        for (other in listOf(checkNotNull(version) - 1, version + 1)) {
            val changed = now.replace("\"version\":$version", "\"version\":$other")
            device.fileSystem.write(BATTLE) { writeUtf8(changed) }
            assertNull(start().battle(null), "version $other")
        }
    }

    /**
     * The files are as [BATTLE_VERSION] 5 writes them, to the letter: with every kind of act, and going on without the
     * acts that no version knows. A new version has files of its own here.
     */
    @Test
    fun `a battle saved by this version is read with all its past, and written the same again`() {
        for ((name, steps) in mapOf("5" to 11, "5-without-past" to 1)) {
            val saved = checkNotNull(javaClass.getResource("/battle/$name.json")).readText()
            device.fileSystem.createDirectories(checkNotNull(BATTLE.parent))
            device.fileSystem.write(BATTLE) { writeUtf8(saved) }
            val combat = start()
            val course = assertNotNull(combat.battle(null), name)
            assertEquals(steps, generateSequence(course) { it.stepBack() }.takeWhile { it.canStepBack }.count(), name)
            combat.choose(null, combat.matchup(null))
            assertEquals(saved, device.fileSystem.read(BATTLE) { readUtf8() }, name)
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
