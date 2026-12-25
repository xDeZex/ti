package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.ui.combat.taking
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Course
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Invasion
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.fight
import orrery.combat.naming
import orrery.combat.playing
import orrery.combat.taking
import orrery.game.clock.TimerRules
import orrery.game.clock.pausedForBattle
import orrery.game.event.TimerSet
import orrery.game.score.adjustPoints
import orrery.game.score.points
import orrery.sync.BattleWord
import orrery.sync.Reign
import orrery.sync.SharedBattle
import orrery.sync.Stamp
import orrery.sync.readSharedBattle
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.game

private val FLEETS = Matchup(
    attacker = Party(counts = mapOf(UnitType.Dreadnought to 2)),
    defender = Party(counts = mapOf(UnitType.Cruiser to 3)),
)

private val Player.battles get() = assertNotNull(app.combat.shared)
private val Player.battle: Course? get() = app.combat.battle(shown.id)
private val Player.fight: Fight get() = assertNotNull(battle).now

private fun course(seed: Long = 1, matchup: Matchup = FLEETS) = Course(assertNotNull(matchup.fight(CATALOG, seed)))

private fun Player.fightItOut(seed: Long = 1, seen: Course? = battle) = app.combat.play(shown.id, course(seed), seen)

/** What a tap on the battle's screen does, for somebody who saw [seen]. */
private fun Player.act(seen: Course? = battle, tap: Course.() -> Course) =
    app.combat.play(shown.id, assertNotNull(seen).tap(), seen)

private suspend fun Player.untilBattle(holds: (Course?) -> Boolean) {
    battles.now.first { it != null && it.game == shown.id && holds(it.course) }
}

/** A joined device can act once it has heard where the battle stands. */
private suspend fun Player.untilActing() {
    untilConnected()
    while (!app.combat.takesActs(shown.id)) delay(1)
}

/** Battles on whole apps over real sockets, as in [SyncTest]. */
@RunWith(RobolectricTestRunner::class)
class BattleSyncTest {
    private suspend fun Evening.pair(): List<Player> {
        val host = player()
        val guest = player()
        guest.join(host, host.share())
        guest.untilActing()
        return listOf(host, guest)
    }

    @Test
    fun `a battle on a joined device stops the clock of the game for all, and its end starts it`() = evening {
        val host = player()
        val guest = player()
        host.app.startGame(game(seats = 3).log.liveActs.first().events + TimerSet(TimerRules.Default))
        guest.join(host, host.shareOpenGame())
        guest.untilActing()
        guest.fightItOut()
        host.until { it.pausedForBattle }
        guest.until { it.pausedForBattle }
        guest.app.combat.done(guest.shown.id)
        host.until { !it.clock.paused }
        guest.until { !it.clock.paused }
        // Written once each, by the host.
        assertEquals(3, host.shown.log.liveActs.size)
    }

    @Test
    fun `a restart on the battle screen of a shared game finds the battle at once`() = evening {
        val players = pair()
        val (host, guest) = players
        host.fightItOut()
        guest.untilBattle { it != null }
        players.forEach { player ->
            player.app.navigator.open(Screen.Fight)
            player.die()
            player.start()
            assertEquals(Screen.Fight, player.app.navigator.current)
            assertNotNull(player.battle)
        }
    }

    @Test
    fun `a battle begun on either device shows on the other, and so does a roll on either`() = evening {
        val (host, guest) = pair()
        for ((one, other) in listOf(host to guest, guest to host)) {
            one.fightItOut()
            other.untilBattle { it != null && !it.canStepBack }
            one.act { roll() }
            other.untilBattle { it?.now?.salvos?.size == 1 }
            assertEquals(one.fight, other.fight)
            assertTrue(assertNotNull(other.battle).forward, "the dice fall there too")
            other.act { roll() }
            one.untilBattle { it?.now?.salvos?.size == 2 }
            assertEquals(one.fight, other.fight)
        }
    }

    /** Every one of them shows the battle that [this] shows, and can take the same steps back. */
    private suspend fun Player.untilSameOn(vararg others: Player) {
        val here = battle
        others.forEach { other ->
            other.untilBattle { if (here == null) it == null else it?.isAs(here) == true }
            assertEquals(battle?.now, other.battle?.now)
        }
    }

    @Test
    fun `a ground battle is shared from the bombardment to its end`() = evening {
        val (host, guest) = pair()
        val invasion = Matchup(
            Battlefield.Ground,
            attacker = Party(counts = mapOf(UnitType.WarSun to 1, UnitType.Infantry to 3)),
            defender = Party(counts = mapOf(UnitType.Infantry to 4, UnitType.Pds to 1)),
        )
        host.app.combat.play(host.shown.id, course(matchup = invasion), host.battle)
        host.untilSameOn(guest)
        assertEquals(FightStep.Roll(Side.Attacker, RollType.Bombardment), guest.fight.step)
        val turns = generateSequence(listOf(guest, host)) { it.reversed() }.iterator()
        while (host.fight.ending == null) {
            val (one, other) = turns.next()
            one.act { if (now.step is FightStep.Roll) roll() else act(now.taking(now.suggestion())) }
            one.untilSameOn(other)
        }
        assertEquals(host.fight.ending, guest.fight.ending)
    }

    @Test
    fun `whoever is hit is called on their own phone, and either device can place the hits`() = evening {
        val host = player()
        host.app.startGame(gameOfFactions().log.liveActs.first().events)
        val code = host.shareOpenGame()
        val guest = player()
        guest.join(host, code)
        guest.untilActing()
        guest.app.sharing.claim(setOf(BEN))
        val rolled = AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) }
        host.app.combat.play(host.shown.id, rolled)
        val call = guest.app.calls.first { it != null }
        assertTrue(Regex("Ben: \\d hits? to take in the battle").matches(assertNotNull(call).words), call.words)
        assertNull(host.app.calls.value)

        host.act { act(now.taking(now.step as FightStep.TakeHits, now.suggestion())) }
        guest.app.calls.first { it == null }
        host.act { stepBack() }
        guest.app.calls.first { it != null }
        guest.act { act(now.taking(now.step as FightStep.TakeHits, now.suggestion())) }
        guest.untilSameOn(host)
        guest.app.calls.first { it == null }
    }

    @Test
    fun `quick taps on a joined device all count, and show there at once`() = evening {
        val (host, guest) = pair()
        guest.fightItOut()
        guest.act { roll() }
        guest.act { roll() }
        assertEquals(2, guest.fight.salvos.size)
        guest.untilSameOn(host)
        assertNull(guest.shown.problem)
    }

    @Test
    fun `two who tap the same at once roll once, and nobody hears of it`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        host.act { roll() }
        guest.act { roll() }
        host.untilSettled(guest)
        assertEquals(1, host.fight.salvos.size)
        assertNull(guest.shown.problem)
    }

    /** All that was said until now has arrived on both, and led to the same. */
    private suspend fun Player.untilSettled(guest: Player) {
        untilHeard(guest)
        assertEquals(battle?.now, guest.battle?.now)
        assertEquals(battle?.canStepBack, guest.battle?.canStepBack)
    }

    @Test
    fun `of two different taps at once the first counts, and the other one hears so`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        guest.act { roll() }
        host.act { again(seed = 77) }
        guest.untilTold()
        assertTrue("faster" in assertNotNull(guest.shown.problem))
        host.untilSameOn(guest)
        assertEquals(77, guest.fight.seed)
        assertEquals(emptyList(), host.fight.salvos)
        guest.act { roll() }
        guest.untilSameOn(host)
        assertEquals(1, host.fight.salvos.size)
        // It is said once.
        host.untilSettled(guest)
        assertNull(guest.shown.problem)
        host.act { stepBack() }
        host.untilSameOn(guest)
        assertNull(guest.shown.problem)
    }

    @Test
    fun `that somebody was faster is taken back at this device's next tap that counts`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        guest.act { roll() }
        host.act { again(seed = 77) }
        guest.untilTold()
        host.untilSameOn(guest)
        guest.act { roll() }
        guest.app.session.state.first { it != null && it.problem == null }
    }

    @Test
    fun `a tap meant for a line of play that was left changes nothing in the new one`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { roll() }
        host.untilSameOn(guest)
        val seen = guest.fight
        // The moments come round again: the late tap names the one the new line stands at.
        host.act { stepBack() }
        host.act { again(seed = 77) }
        host.act { roll() }
        assertEquals(seen.moment, host.fight.moment)
        val holds = host.fight
        guest.act { roll() }
        guest.untilTold()
        assertEquals(holds, host.fight)
        host.untilSameOn(guest)
    }

    @Test
    fun `a screen that has not caught up yet does not act on the host either`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        val seen = host.battle
        guest.act { roll() }
        guest.untilSameOn(host)
        host.act(seen) { again(seed = 77) }
        host.fightItOut(seed = 5, seen = seen)
        host.app.combat.done(host.shown.id, seen)
        assertEquals(1, host.fight.salvos.size)
    }

    @Test
    fun `a step back and another start are everybody's`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { roll() }
        host.untilSameOn(guest)
        val rolled = guest.fight
        guest.act { stepBack() }
        guest.untilSameOn(host)
        host.act { roll() }
        host.untilSameOn(guest)
        assertEquals(rolled, guest.fight, "the same dice again")
        guest.act { again(seed = 77) }
        guest.untilSameOn(host)
        host.act { stepBack() }
        host.untilSameOn(guest)
        assertEquals(rolled, guest.fight)
    }

    @Test
    fun `a battle that another took the place of is had back on every device`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { roll() }
        host.untilSameOn(guest)
        val first = host.fight
        guest.app.combat.begin(guest.shown.id, course(seed = 9))
        guest.untilSameOn(host)
        assertEquals(9, host.fight.seed)

        assertTrue(guest.app.combat.bringBack(guest.shown.id))
        guest.untilSameOn(host)
        assertEquals(first, host.fight)
        assertEquals(9, assertNotNull(guest.app.combat.setAside(guest.shown.id)).now.seed)
    }

    @Test
    fun `the battle that another took the place of is had back after a restart too`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { roll() }
        host.untilSameOn(guest)
        val first = host.fight
        guest.app.combat.begin(guest.shown.id, course(seed = 9))
        guest.untilSameOn(host)
        guest.die()
        guest.start()
        guest.untilActing()

        assertEquals(first, guest.app.combat.setAside(guest.shown.id)?.now)
        assertTrue(guest.app.combat.bringBack(guest.shown.id))
        guest.untilSameOn(host)
        assertEquals(first, host.fight)
    }

    @Test
    fun `after a restart a battle that is on the table of the shared game is not offered`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { roll() }
        host.untilSameOn(guest)
        val first = assertNotNull(host.battle)
        host.app.combat.begin(host.shown.id, course(seed = 9))
        host.untilSameOn(guest)
        guest.app.combat.begin(guest.shown.id, first)
        guest.untilSameOn(host)
        assertEquals(first.now, host.fight)
        host.die()
        host.start()

        assertNull(host.app.combat.setAside(host.shown.id))
        assertEquals(9, guest.app.combat.setAside(guest.shown.id)?.now?.seed)
    }

    @Test
    fun `of two battles begun at once there is one`() = evening {
        val (host, guest) = pair()
        host.fightItOut(seed = 1)
        guest.fightItOut(seed = 2)
        guest.untilTold()
        assertEquals(1, guest.fight.seed)
        assertEquals(1, host.fight.seed)
    }

    @Test
    fun `anyone puts it away, and then it is gone for all, after a restart too`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        guest.app.combat.done(guest.shown.id)
        host.untilBattle { it == null }
        guest.die()
        host.die()
        host.start()
        guest.start()
        guest.untilActing()
        assertNull(host.battle)
        assertNull(guest.battle)
    }

    /** A battle that is over, begun on the joined device from the fleets entered there. */
    private suspend fun Player.fightToTheEndWith(host: Player) {
        app.combat.choose(shown.id, FLEETS)
        fightItOut()
        act { act(now.playing(Side.Defender, Play.AddHits(Side.Attacker, 1))) }
        while (fight.step != null) {
            act { if (now.step is FightStep.Roll) roll() else act(now.taking(now.suggestion())) }
        }
        untilSameOn(host)
        host.untilSettled(this)
    }

    @Test
    fun `Done on a joined device leaves it clean sides once the host has it`() = evening {
        val (host, guest) = pair()
        guest.fightToTheEndWith(host)
        guest.app.combat.done(guest.shown.id)
        assertEquals(FLEETS, guest.app.combat.matchup(guest.shown.id), "nobody knows yet whether it counts")
        host.untilBattle { it == null }
        host.untilHeard(guest)
        assertEquals(Matchup(), guest.app.combat.matchup(guest.shown.id))
    }

    @Test
    fun `a Done that the host does not take costs a joined device no fleets`() = evening {
        val (host, guest) = pair()
        guest.fightToTheEndWith(host)
        host.app.combat.begin(host.shown.id, course(seed = 5, matchup = FLEETS.swapped()))
        guest.app.combat.done(guest.shown.id)
        guest.untilTold()
        host.untilSettled(guest)
        assertEquals(5, guest.fight.seed)
        assertEquals(FLEETS, guest.app.combat.matchup(guest.shown.id))
    }

    @Test
    fun `fleets entered while a Done is on its way stay`() = evening {
        val (host, guest) = pair()
        guest.fightToTheEndWith(host)
        guest.app.combat.done(guest.shown.id)
        guest.app.combat.choose(guest.shown.id, FLEETS.swapped())
        host.untilBattle { it == null }
        host.untilHeard(guest)
        assertEquals(FLEETS.swapped(), guest.app.combat.matchup(guest.shown.id))
    }

    @Test
    fun `an invasion begun while a Done is on its way stays, with its sides`() = evening {
        val (host, guest) = pair()
        guest.fightToTheEndWith(host)
        val planet = Invasion(FLEETS.swapped().copy(field = Battlefield.Ground), troopsKnown = true)
        guest.app.combat.done(guest.shown.id)
        guest.app.combat.invade(guest.shown.id, planet)
        host.untilBattle { it == null }
        host.untilHeard(guest)
        assertEquals(planet.sides, guest.app.combat.matchup(guest.shown.id))
        assertEquals(planet, guest.app.combat.invasion(guest.shown.id))
    }

    @Test
    fun `whoever joins or comes back finds the battle as it stands, with its steps back`() = evening {
        val host = player()
        val code = host.share()
        host.fightItOut()
        host.act { roll() }
        val guest = player()
        guest.join(host, code)
        guest.untilActing()
        host.untilSameOn(guest)
        assertFalse(assertNotNull(guest.battle).forward, "dice of the past lie still")

        guest.die()
        host.act { roll() }
        host.act { stepBack() }
        host.act { again(seed = 77) }
        guest.start()
        assertEquals(1, guest.fight.salvos.size)
        assertFalse(guest.app.combat.takesActs(guest.shown.id))
        guest.untilActing()
        host.untilSameOn(guest)
        assertTrue(guest.app.combat.takesActs(guest.shown.id))
        guest.act { stepBack() }
        guest.untilSameOn(host)
        assertEquals(1, host.fight.salvos.size)
    }

    @Test
    fun `a device that is cut off shows the battle and leads it nowhere`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        host.die()
        guest.act { roll() }
        guest.untilCutOff()
        guest.untilBattle { it?.canStepBack == false }
        guest.act { roll() }
        assertEquals(emptyList(), guest.fight.salvos)
        host.start()
        guest.untilActing()
        guest.act { roll() }
        guest.untilSameOn(host)
        assertEquals(1, host.fight.salvos.size)
    }

    @Test
    fun `a host that restarts has the battle, and hears of what it did not save`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        val saved = host.battleFile()
        guest.untilBattle { it != null }
        guest.act { roll() }
        guest.untilSameOn(host)
        host.die()
        guest.untilCutOff()
        host.device.fileSystem.write(BATTLES / "${host.shown.id.value}.json") { writeUtf8(saved) }
        host.start()
        assertEquals(emptyList(), host.fight.salvos)
        host.untilBattle { it?.now?.salvos?.size == 1 }
        guest.untilActing()
        assertEquals(host.fight, guest.fight)
        guest.act { roll() }
        guest.untilSameOn(host)
    }

    private fun Player.battleFile() = device.fileSystem.read(BATTLES / "${shown.id.value}.json") { readUtf8() }

    @Test
    fun `whoever takes over goes on with the battle, and gets what only another one heard`() = seeingEachOther { air ->
        val (old, next, third) = table(3, air)
        old.fightItOut()
        old.untilSameOn(next, third)
        next.away()
        next.untilCutOff()
        old.act { roll() }
        old.untilSameOn(third)
        old.die()
        third.untilCutOff()
        next.back()
        next.takeOver()
        next.untilBattle { it?.now?.salvos?.size == 1 }
        third.untilActing()
        next.untilSameOn(third)
        third.act { roll() }
        third.untilSameOn(next)

        old.start()
        old.untilActing()
        next.untilSameOn(old)
        old.act { stepBack() }
        old.untilSameOn(next, third)
    }

    @Test
    fun `an old host that fought on alone takes the battle of those who went on without it`() = seeingEachOther { air ->
        val (old, next) = table(2, air)
        old.fightItOut()
        old.untilSameOn(next)
        old.away()
        next.takeOver()
        next.act { again(seed = 77) }
        repeat(3) { old.act { roll().let { if (it.now.step is FightStep.Roll) it else it.stepBack() } } }
        old.act { again(seed = 5) }
        old.act { again(seed = 6) }
        old.back()
        old.untilActing()
        next.untilSameOn(old)
        assertEquals(77, next.fight.seed)
    }

    @Test
    fun `an old host that fought on alone keeps its battle where nobody has acted in it since`() =
        seeingEachOther { air ->
            val (old, next) = table(2, air)
            old.fightItOut()
            old.untilSameOn(next)
            old.away()
            next.takeOver()
            old.act { again(seed = 5) }
            old.back()
            old.untilActing()
            next.untilBattle { it?.now?.seed == 5L }
        }

    @Test
    fun `a battle begun before the game was shared is shared with it, and one from Home stays there`() = evening {
        val host = player()
        val guest = player()
        guest.app.combat.play(null, course(seed = 9))
        host.app.startGame(game(seats = 3).log.liveActs.first().events)
        host.fightItOut()
        host.act { roll() }
        assertFalse(host.device.fileSystem.exists(BATTLES))
        val code = host.shareOpenGame()
        assertEquals(1, host.fight.salvos.size)
        guest.join(host, code)
        guest.untilActing()
        host.untilSameOn(guest)
        assertFalse(guest.app.combat.isElsewhere(guest.shown.id), "it takes the place of none")
        guest.app.combat.done(guest.shown.id)
        host.untilBattle { it == null }
        guest.die()
        guest.start()
        assertEquals(9, guest.app.combat.battle(null)?.now?.seed)
        assertNull(host.app.combat.battle(null))
        assertNull(host.battle)
    }

    @Test
    fun `whoever leaves goes on with the battle alone, and finds that of the others on coming back`() = evening {
        val host = player()
        val guest = player()
        val code = host.share()
        guest.join(host, code)
        guest.untilActing()
        host.fightItOut()
        host.untilSameOn(guest)
        guest.app.sharing.leave()
        guest.act { roll() }
        guest.act { again(seed = 77) }
        assertEquals(77, guest.fight.seed)
        assertEquals(1, host.fight.seed)
        guest.join(host, code)
        guest.untilActing()
        host.untilSameOn(guest)
        assertEquals(1, guest.fight.seed)
    }

    @Test
    fun `a battle of another version is held, passed on and handed over, by a device that cannot show it`() =
        seeingEachOther { air ->
            val (host, next, third) = table(3, air)
            val id = host.shown.id
            val newer = SharedBattle(Stamp(Reign(0, ""), 0, "n"), version = 99, "of tomorrow")
            host.battles.told(0, BattleWord(newer, after = "").encode())
            val all = listOf(host, next, third)
            all.forEach { player ->
                player.battles.now.first { it?.unreadable == true }
                assertNull(player.battle)
                assertTrue(player.app.combat.isUnreadable(id))
            }
            host.die()
            next.takeOver()
            third.untilActing()
            all.drop(1).forEach { assertTrue("of tomorrow" in it.battleFile()) }
            assertTrue(next.app.combat.isUnreadable(id))
            // The app is updated, or somebody begins another in its place on purpose.
            next.fightItOut()
            next.untilSameOn(third)
            assertFalse(third.app.combat.isUnreadable(id))
        }

    @Test
    fun `a body that is no battle changes nothing, and costs nobody the connection`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        val good = Json.parseToJsonElement(host.battleFile()).jsonObject.getValue("state").jsonObject
        val stamp = good.getValue("stamp").jsonObject
        val id = stamp.getValue("id").jsonPrimitive.content
        val text = good.getValue("battle").jsonPrimitive.content
        fun say(battle: String, after: String? = id) = buildJsonObject {
            putJsonObject("battle") {
                put("stamp", JsonObject(stamp + ("id" to JsonPrimitive("other"))))
                put("version", BATTLE_VERSION)
                put("battle", battle)
            }
            put("after", after)
        }.toString()
        assertTrue(""""dreadnought":2""" in text, text)
        val bodies = listOf(
            "", "{", "[]", "{}", "null", "[".repeat(100_000),
            say("{}"), say("["), say(text.replace(""""mark":"""", """"mark":"x""")),
            say(text.replace(""""dreadnought":2""", """"dreadnought":2000000000""")),
            say(text.replace(""""dreadnought":2""", """"dreadnought":-1""")),
            say(text.replace(""""seed":1""", """"seed":"one"""")),
            say(text, after = null),
            say("x".repeat(200_000)),
        )
        val before = host.battleFile()
        for (body in bodies) {
            host.battles.told(0, body)
            guest.battles.heard(body)
        }
        assertEquals(before, host.battleFile())
        host.untilSettled(guest)
        guest.act { roll() }
        guest.untilSameOn(host)
        assertEquals(1, host.fight.salvos.size)
    }

    @Test
    fun `an act that makes the battle too long to share counts on neither device, and says so`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.act { act(now.playing(Side.Defender, Play.AddHits(Side.Attacker, 1))) }
        host.untilSameOn(guest)
        for (one in listOf(host, guest)) {
            one.act { act(now.naming(0, "x".repeat(200_000))) }
            assertTrue("too long" in assertNotNull(one.shown.problem))
        }
        host.untilSettled(guest)
        assertNull(host.fight.plays.single().card)
        guest.act { act(now.naming(0, "Courageous")) }
        guest.untilSameOn(host)
    }

    @Test
    fun `under a host that shares no battles each device has its own, as before there were any to share`() = evening {
        val host = player(battles = false)
        val code = host.share()
        val guest = player()
        guest.app.combat.play(host.shown.id, course(seed = 9), seen = null)
        guest.join(host, code)
        assertEquals(9, guest.fight.seed, "its own from before is there")
        assertTrue(guest.app.combat.takesActs(guest.shown.id))
        assertTrue("newer Orrery" in assertNotNull(guest.app.combat.note(guest.shown.id)))
        guest.act { roll() }
        host.fightItOut(seed = 2)
        host.untilHeard(guest)
        assertEquals(1, guest.fight.salvos.size)
        assertEquals(2, host.fight.seed)
        assertNull(guest.shown.problem)

        host.die()
        guest.untilCutOff()
        guest.act { roll() }
        assertEquals(2, guest.fight.salvos.size, "nor does it need the host")
        guest.die()
        guest.start()
        assertEquals(2, guest.fight.salvos.size)
        host.start()
        guest.untilConnected()
        assertEquals(2, guest.fight.salvos.size)
    }

    @Test
    fun `a battle goes on here when a device takes over that shares none, and is shared again by the next`() =
        seeingEachOther { air ->
            val host = player(on = air)
            val code = host.share()
            val old = player(on = air, battles = false).also { it.join(host, code) }
            val third = player(on = air).also { it.join(host, code) }
            third.untilActing()
            host.fightItOut()
            host.untilSameOn(third)
            host.die()
            old.takeOver()
            third.untilConnected()
            assertTrue("newer Orrery" in assertNotNull(third.app.combat.note(third.shown.id)))
            third.act { roll() }
            third.act { roll() }
            assertEquals(2, third.fight.salvos.size)

            // Its app is updated.
            old.die()
            third.untilCutOff()
            third.act { stepBack() }
            old.start(battles = true)
            old.untilBattle { it?.now?.salvos?.size == 1 }
            third.untilActing()
            assertNull(third.app.combat.note(third.shown.id))
            third.untilSameOn(old)
            old.act { roll() }
            old.untilSameOn(third)
        }

    /** Whatever either said until now has arrived: what is said now is answered behind it. */
    private suspend fun Player.untilHeard(guest: Player) {
        guest.play { adjustPoints(CLEO, 1) }
        val points = guest.shown.game.points(CLEO)
        guest.until { it.points(CLEO) == points + 1 }
    }

    @Test
    fun `however many fights came before, the last one goes on`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        repeat(100) { seed ->
            guest.act { again(seed.toLong()) }
            guest.act { roll() }
        }
        guest.untilSameOn(host)
        guest.act { roll() }
        assertNull(guest.shown.problem)
        assertEquals(2, guest.fight.salvos.size)
        assertTrue(assertNotNull(guest.battle).canStepBack)
        guest.untilSameOn(host)
        assertTrue(assertNotNull(host.battle).forward, "the dice fall there as ever")
        guest.act { again(seed = 77) }
        guest.untilSameOn(host)
        assertEquals(77, host.fight.seed)
        host.act { roll() }
        host.untilSameOn(guest)
        assertEquals(1, guest.fight.salvos.size)
    }

    @Test
    fun `a host that says it is later than ever does not end the battles for whoever takes over`() =
        seeingEachOther { air ->
            val (host, next, third) = table(3, air)
            next.untilActing()
            third.untilActing()
            val reign = Reign(next.member().term, next.member().host)
            for (one in listOf(next, third)) {
                one.battles.heard(SharedBattle(Stamp(reign, Int.MAX_VALUE, "last"), version = 0).encode())
            }
            host.die()
            next.takeOver()
            third.untilActing()
            next.fightItOut()
            next.untilSameOn(third)
            third.act { roll() }
            third.untilSameOn(next)
            assertEquals(1, next.fight.salvos.size)
        }

    @Test
    fun `a battle from before sharing that cannot be shared is there again after`() = evening {
        val host = player()
        host.app.startGame(game(seats = 3).log.liveActs.first().events)
        host.fightItOut()
        host.act { act(now.playing(Side.Defender, Play.AddHits(Side.Attacker, 1))) }
        host.act { act(now.naming(0, "x".repeat(200_000))) }
        host.shareOpenGame()
        assertTrue("cannot be shared" in assertNotNull(host.shown.problem))
        assertNull(host.battle)
        assertTrue(host.app.combat.isOwnAct(host.shown.id), "nobody else has put it away")
        host.app.sharing.stop()
        assertEquals(1, host.fight.plays.size)
    }

    @Test
    fun `of a battle from before sharing with many fights the last one is shared`() = evening {
        val host = player()
        host.app.startGame(game(seats = 3).log.liveActs.first().events)
        host.fightItOut()
        repeat(201) { host.act { again(seed = it + 2L) } }
        host.act { roll() }
        val guest = player()
        guest.join(host, host.shareOpenGame())
        guest.untilActing()
        host.untilSameOn(guest)
        assertEquals(202, guest.fight.seed)
        assertEquals(1, guest.fight.salvos.size)
        assertNull(host.shown.problem)
    }

    @Test
    fun `a battle that whoever takes over never heard of wins over what it had to itself`() = seeingEachOther { air ->
        val host = player(on = air)
        val code = host.share()
        val next = player(on = air)
        next.app.combat.play(host.shown.id, course(seed = 9), seen = null)
        val third = player(on = air)
        next.join(host, code)
        third.join(host, code)
        next.untilActing()
        third.untilActing()
        next.away()
        next.untilCutOff()
        host.fightItOut()
        host.untilSameOn(third)
        host.die()
        third.untilCutOff()
        next.back()
        next.takeOver()
        third.untilActing()
        next.untilBattle { it != null }
        assertEquals(1, third.fight.seed)
        next.untilSameOn(third)
    }

    @Test
    fun `a battle that others had wins over the own one of an updated host, which gets that back alone`() =
        seeingEachOther { air ->
            val host = player(on = air)
            val code = host.share()
            val old = player(on = air, battles = false)
            old.join(host, code)
            val third = player(on = air)
            third.join(host, code)
            third.untilActing()
            host.fightItOut()
            host.untilSameOn(third)
            old.fightItOut(seed = 9)
            host.die()
            old.takeOver()
            third.untilConnected()
            old.die()
            third.untilCutOff()
            old.start(battles = true)
            third.untilActing()
            old.untilBattle { it?.now?.seed == 1L }
            assertEquals(1, third.fight.seed)
            third.app.combat.done(third.shown.id)
            old.untilBattle { it == null }
            old.app.sharing.stop()
            assertEquals(9, old.fight.seed)
        }

    @Test
    fun `a battle begun under a host that shares none is that of all once it does`() = evening {
        val host = player(battles = false)
        val guest = player()
        guest.join(host, host.share())
        guest.fightItOut(seed = 9)
        guest.act { roll() }
        host.die()
        guest.untilCutOff()
        host.start(battles = true)
        guest.untilActing()
        assertEquals(9, guest.fight.seed)
        host.untilSameOn(guest)
        host.act { roll() }
        host.untilSameOn(guest)
        host.app.combat.done(host.shown.id)
        guest.untilBattle { it == null }
        guest.app.sharing.leave()
        assertNull(guest.battle, "it was put away, and does not come back")
    }

    @Test
    fun `whoever takes over from a host that shares none brings what it fought meanwhile`() = seeingEachOther { air ->
        val host = player(on = air)
        val code = host.share()
        val old = player(on = air, battles = false).also { it.join(host, code) }
        val third = player(on = air).also { it.join(host, code) }
        third.untilActing()
        host.fightItOut()
        host.untilSameOn(third)
        host.app.combat.done(host.shown.id)
        third.untilBattle { it == null }
        host.die()
        old.takeOver()
        third.untilConnected()
        third.fightItOut(seed = 9)
        old.die()
        third.takeOver()
        assertEquals(9, third.fight.seed)
        host.start()
        host.untilActing()
        third.untilSameOn(host)
    }

    @Test
    fun `a battle begun alone after the shared one was put away is shared with the game again`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        host.app.combat.done(host.shown.id)
        guest.untilBattle { it == null }
        host.app.sharing.stop()
        guest.untilCutOff()
        host.fightItOut(seed = 5)
        host.shareOpenGame()
        guest.untilActing()
        guest.untilBattle { it?.now?.seed == 5L }
        host.untilSameOn(guest)
    }

    @Test
    fun `fleets that are too large to share are not said to have fought for too long`() = evening {
        val (host, guest) = pair()
        val crowd = FLEETS.copy(attacker = Party(counts = mapOf(UnitType.Fighter to 31)))
        for (one in listOf(host, guest)) {
            assertFalse(one.app.combat.play(one.shown.id, course(matchup = crowd), seen = null))
            assertTrue("too large" in assertNotNull(one.shown.problem))
            assertNull(one.battle)
        }
    }

    @Test
    fun `a tap for what has just passed is said to be lost, unless it is one's own second one`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        val seen = host.battle
        host.act { roll() }
        host.act(seen) { again(seed = 77) }
        assertNull(host.shown.problem)
        host.untilSameOn(guest)
        val before = host.battle
        guest.act { roll() }
        guest.untilSameOn(host)
        host.act(before) { again(seed = 77) }
        assertTrue("faster" in assertNotNull(host.shown.problem))
    }

    @Test
    fun `a tap on its way when the host goes is said to be uncertain`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        host.die()
        guest.act { roll() }
        guest.untilCutOff()
        assertTrue("Your last tap may or may not have counted" in assertNotNull(guest.shown.problem))
        assertEquals(emptyList(), guest.fight.salvos)
    }

    @Test
    fun `a battle from before that nobody saw does not come up for all when its device takes over`() =
        seeingEachOther { air ->
            val host = player(on = air)
            val code = host.share()
            val next = player(on = air)
            next.app.combat.play(host.shown.id, course(seed = 9), seen = null)
            val third = player(on = air)
            next.join(host, code)
            third.join(host, code)
            next.untilActing()
            third.untilActing()
            assertNull(next.battle)
            host.die()
            next.takeOver()
            third.untilActing()
            assertNull(next.battle)
            assertNull(third.battle)
            next.die()
            third.untilCutOff()
            next.start()
            third.untilActing()
            assertNull(next.battle)
            assertNull(third.battle)
        }

    @Test
    fun `whoever tapped the same as another did it too, and is not called for it`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        host.act { roll() }
        guest.act { roll() }
        host.untilSettled(guest)
        assertTrue(assertNotNull(guest.battles.of(guest.shown.id)).here)
        host.act { roll() }
        host.untilSameOn(guest)
        assertFalse(assertNotNull(guest.battles.of(guest.shown.id)).here)
    }

    @Test
    fun `hits that waited before the host restarted call nobody on it again`() = evening {
        val host = player()
        host.app.startGame(gameOfFactions().log.liveActs.first().events)
        host.shareOpenGame()
        host.app.sharing.claim(setOf(BEN))
        // The turn is Anna's, so only the battle could call.
        host.app.combat.play(host.shown.id, AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) })
        host.die()
        host.start()
        val calls = host.app.calls
        host.untilSharing<SharingState.Hosting> { it.addresses.isNotEmpty() }
        delay(100)
        assertNull(calls.value)
        assertTrue(host.fight.waitsForHits(Side.Defender))
    }

    @Test
    fun `a game that is deleted takes its battle along`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        val id = guest.shown.id
        guest.app.sharing.leave()
        guest.app.navigator.home()
        guest.app.delete(id, Dispatchers.Unconfined)
        assertFalse(guest.device.fileSystem.exists(BATTLES / "${id.value}.json"))
        assertEquals(emptyList(), host.fight.salvos)
    }

    @Test
    fun `however late a state says it is, the battle goes on after it`() = evening {
        val (host, guest) = pair()
        host.fightItOut()
        host.untilSameOn(guest)
        val saved = Json.parseToJsonElement(host.battleFile()).jsonObject.getValue("state").toString()
        val reign = assertNotNull(readSharedBattle(saved)).stamp.reign
        for (turn in listOf(Int.MAX_VALUE, 1_000_000_001, 1_000_000_000)) {
            val late = SharedBattle(Stamp(reign, turn, "late $turn"), version = 0)
            host.battles.told(0, BattleWord(late).encode())
        }
        assertNull(host.battle)
        host.untilSameOn(guest)
        guest.fightItOut()
        guest.untilSameOn(host)
        host.act { roll() }
        host.untilSameOn(guest)
    }
}
