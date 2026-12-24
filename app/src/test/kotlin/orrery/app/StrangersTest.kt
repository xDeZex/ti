package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import okio.Buffer

class StrangersTest {
    private class Idler(override val from: String) : Wire {
        override val source = Buffer()
        override val sink = Buffer()

        override fun patience(milliseconds: Int) = Unit

        override fun finish() = Unit

        override fun close() = Unit
    }

    private val strangers = Strangers()

    @Test
    fun `an address with many connections pushes out only its own`() {
        val other = Idler("b")
        assertNull(strangers.add(other))
        val idlers = List(9) { Idler("a") }
        assertEquals(listOf(null, null) + idlers.take(7), idlers.map(strangers::add))
        assertNull(strangers.add(Idler("b")))
        assertEquals(other, strangers.add(Idler("b")))
    }

    @Test
    fun `with many addresses the oldest goes, unless it has shown the code`() {
        val idlers = List(32) { Idler("$it") }
        idlers.forEach { assertNull(strangers.add(it)) }
        strangers.remove(idlers[0])
        assertNull(strangers.add(Idler("x")))
        assertEquals(idlers[1], strangers.add(Idler("y")))
    }

    @Test
    fun `one that has not sent its hello goes before an older one that has`() {
        val idlers = List(32) { Idler("$it") }
        idlers.forEach(strangers::add)
        strangers.heard(idlers[0])
        assertEquals(idlers[1], strangers.add(Idler("x")))
    }

    @Test
    fun `of one address, the one without a hello goes first`() {
        val (first, second) = List(2) { Idler("a") }
        strangers.add(first)
        strangers.add(second)
        strangers.heard(first)
        assertEquals(second, strangers.add(Idler("a")))
    }
}
