package orrery.testkit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import okio.buffer

class FakeHttpTest {
    private val http = FakeHttp()

    @Test
    fun `a canned body is served every time and the requests are kept`() {
        http.respond("https://a", "hello".encodeUtf8())
        repeat(2) { assertEquals("hello", http.get("https://a").buffer().readUtf8()) }
        assertEquals(listOf("https://a", "https://a"), http.requests)
    }

    @Test
    fun `an unknown url fails`() {
        assertFailsWith<IOException> { http.get("https://b") }
    }
}
