package orrery.sync

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import okio.ByteString.Companion.decodeHex
import org.junit.Test

class JoinCodeTest {
    @Test
    fun `a code shows eight characters in two groups`() {
        assertEquals("0000-0000", JoinCode.of("0000000000".decodeHex()).toString())
        assertEquals("ZZZZ-ZZZZ", JoinCode.of("ffffffffff".decodeHex()).toString())
        assertEquals("0000-0001", JoinCode.of("0000000001ff".decodeHex()).toString())
    }

    @Test
    fun `every one of the forty bits counts`() {
        val codes = (0 until 40).map { JoinCode.of("%010x".format(1L shl it).decodeHex()) }
        assertEquals(40, codes.toSet().size)
    }

    @Test
    fun `too few random bytes make no code`() {
        assertFailsWith<IllegalArgumentException> { JoinCode.of("00000000".decodeHex()) }
    }

    @Test
    fun `what is shown is read back`() {
        val code = JoinCode.of("9e3779b97f".decodeHex())
        assertEquals(code, JoinCode.parse(code.toString()))
        assertNotEquals(code, JoinCode.of("9e3779b97e".decodeHex()))
    }

    @Test
    fun `case, spaces, dashes and look-alikes do not matter`() {
        val code = JoinCode.parse("K7QM-2XRP")
        assertEquals("K7QM-2XRP", code.toString())
        assertEquals(code, JoinCode.parse(" k7qm 2xrp "))
        assertEquals(code, JoinCode.parse("k-7-q-m2xrp"))
        assertEquals("0011-1000", JoinCode.parse("oOiI-lOo0").toString())
    }

    @Test
    fun `anything else is no code`() {
        listOf("", "K7QM-2XR", "K7QM-2XRPA", "K7QM-2XRU", "K7QM_2XRP", "K7QM-2XR!").forEach {
            assertNull(JoinCode.parse(it), it)
        }
    }
}
