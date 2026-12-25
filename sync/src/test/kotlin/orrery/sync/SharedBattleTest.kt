package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The texts here are what devices send each other and have in their files. They do not change within a battle version. */
class SharedBattleTest {
    private val stamp = Stamp(Reign(2, "me"), 7, "x1")
    private val battle = SharedBattle(stamp, version = 5, battle = """{"a":1}""")
    private val over = SharedBattle(stamp, version = 5)

    private val stampText = """{"reign":{"term":2,"host":"me"},"turn":7,"id":"x1"}"""
    private val battleText = """{"stamp":$stampText,"version":5,"battle":"{\"a\":1}"}"""
    private val overText = """{"stamp":$stampText,"version":5}"""
    private val noneText = """{"stamp":{"reign":{"term":0,"host":""},"turn":0,"id":""},"version":0}"""

    private fun stamped(turn: Long, id: String) =
        """{"stamp":{"reign":{"term":2,"host":"me"},"turn":$turn,"id":"$id"},"version":5}"""

    @Test
    fun `a battle is written as it always was, and what is not there is left out`() {
        assertEquals(battleText, battle.encode())
        assertEquals(overText, over.encode())
        assertEquals(noneText, SharedBattle.None.encode())
    }

    @Test
    fun `what is said to the host is written as it always was`() {
        assertEquals("""{"battle":$battleText,"after":"x0"}""", BattleWord(battle, after = "x0").encode())
        assertEquals("""{"battle":$overText,"after":""}""", BattleWord(over, after = "").encode())
        assertEquals("""{"battle":$overText}""", BattleWord(over).encode())
    }

    @Test
    fun `a battle is read as it was written`() {
        assertEquals(battle, readSharedBattle(battleText))
        assertEquals(over, readSharedBattle(overText))
        assertEquals(over, readSharedBattle("""{"stamp":$stampText,"version":5,"battle":null}"""))
        assertEquals(SharedBattle.None, readSharedBattle(noneText))
        assertEquals(BattleWord(battle, "x0"), readBattleWord("""{"battle":$battleText,"after":"x0"}"""))
        assertEquals(BattleWord(over), readBattleWord("""{"battle":$overText}"""))
        assertEquals(BattleWord(over), readBattleWord("""{"battle":$overText,"after":null}"""))
    }

    @Test
    fun `what a newer app says besides is passed over`() {
        val newer = """{"new":[1],"stamp":{"reign":{"term":2,"host":"me","new":{}},"turn":7,"id":"x1","new":1},""" +
            """"version":5,"new2":null}"""
        assertEquals(over, readSharedBattle(newer))
        assertEquals(BattleWord(over, "x0"), readBattleWord("""{"battle":$newer,"after":"x0","new":"y"}"""))
    }

    @Test
    fun `what is no battle is not read`() {
        val bodies = listOf(
            "", "{", "[]", "{}", "null",
            """{"stamp":$stampText}""",
            """{"version":5}""",
            """{"stamp":{"reign":{"term":2,"host":"me"},"id":"x1"},"version":5}""",
            """{"stamp":{"turn":7,"id":"x1"},"version":5}""",
            """{"stamp":$stampText,"version":"five"}""",
            stamped(Int.MAX_VALUE + 1L, "x1"),
        )
        for (body in bodies) {
            assertNull(readSharedBattle(body), body)
            assertNull(readBattleWord(body), body)
            assertNull(readBattleWord("""{"battle":$body,"after":"x0"}"""), body)
        }
    }

    @Test
    fun `a state has a turn and an id that can have come about, and one too late is the last`() {
        val longest = "i".repeat(64)
        assertEquals(1, readSharedBattle(stamped(1, longest))?.stamp?.turn)
        for (turn in listOf(0L, -1L)) assertNull(readSharedBattle(stamped(turn, "x")), "$turn")
        for (id in listOf("", longest + "i")) assertNull(readSharedBattle(stamped(1, id)), id)
        val read = listOf(999_999_999, 1_000_000_000, 1_000_000_001, Int.MAX_VALUE).map {
            readSharedBattle(stamped(it.toLong(), "x"))?.stamp?.turn
        }
        assertEquals(listOf<Int?>(999_999_999, 1_000_000_000, 1_000_000_000, 1_000_000_000), read)
    }

    @Test
    fun `a later state that is told has a whole stamp, and an act only an id`() {
        fun told(turn: Long, id: String) = readBattleWord("""{"battle":${stamped(turn, id)}}""")
        fun acted(turn: Long, id: String) = readBattleWord("""{"battle":${stamped(turn, id)},"after":""}""")
        val longest = "i".repeat(64)
        assertEquals(1_000_000_000, told(1_000_000_000, longest)?.battle?.stamp?.turn)
        for (turn in listOf(-1L, 0L, 1_000_000_001L)) {
            assertNull(told(turn, "x"), "$turn")
            assertEquals(turn.toInt(), acted(turn, longest)?.battle?.stamp?.turn)
        }
        for (id in listOf("", longest + "i")) {
            assertNull(told(1, id), id)
            assertNull(acted(1, id), id)
        }
        assertNull(readBattleWord("""{"battle":$noneText}"""))
    }

    @Test
    fun `the later state has the later reign or the later turn, whatever its id`() {
        assertEquals(0, stamp.compareTo(stamp.copy(id = "a")))
        assertEquals(listOf(-1, 1), listOf(8, 6).map { stamp.compareTo(stamp.copy(turn = it)) })
        assertEquals(-1, stamp.compareTo(Stamp(Reign(3, "a"), 1, "a")))
        assertEquals(-1, stamp.compareTo(Stamp(Reign(2, "n"), 1, "a")))
    }
}
