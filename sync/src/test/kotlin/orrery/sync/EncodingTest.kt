package orrery.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.ByteString.Companion.encodeUtf8
import orrery.game.GameId
import orrery.game.event.TurnEnded
import orrery.testkit.ANNA

class EncodingTest {
    @Test
    fun `every message is read back equal`() {
        val toHost = listOf(
            Hello(PROTOCOL),
            Hello(PROTOCOL, Copy(GameId("one"), 3, "x"), Reign(2, "h"), listOf("battle"), listOf("10.0.0.1:1")),
            Propose(1, 2, Do(listOf(TurnEnded(ANNA)))),
            Propose(1, 2, TakeBack(3)),
            Propose(1, 2, BringBack),
            AskTime(5),
            Rest(2, listOf("""{"t":"later"}""", "x".repeat(2 * MAX_PROPOSAL)), 9),
            Topic("battle", "{}"),
        )
        toHost.forEach { assertEquals(it, readToHost(it.encode())) }
        val toGuest = listOf(
            Welcome(GameId("one"), 4, Reign(1, "h"), listOf("battle"), apart = true),
            Lines(2, listOf("""{"t":"later"}""", "ä\u0001")),
            Declined,
            Answer(1),
            Answer(1, Refusal.Stale),
            Time(1, 2),
            Topic("battle", "{}"),
            Bye(Parting.Closed),
            Bye(Parting.NotSaved),
        )
        toGuest.forEach { assertEquals(it, readToGuest(it.encode())) }
    }

    /** A number left out would be read as the reader's own, and an older app would blame this one for being old. */
    @Test
    fun `a goodbye always says the host's version`() {
        assertTrue("\"protocol\":$PROTOCOL" in Bye(Parting.Protocol).encode().utf8())
    }

    private fun host(text: String) = readToHost(text.encodeUtf8())

    @Test
    fun `of a newer app's message what it takes to answer is read`() {
        assertEquals(Hello(PROTOCOL + 1), host("""{"t":"hello","protocol":${PROTOCOL + 1},"wants":"more"}"""))
        val event = """{"t":"propose","id":4,"base":7,"wish":{"t":"do","events":[{"t":"later"}]}}"""
        assertEquals(Propose(4, 7, Unreadable), host(event))
        assertEquals(Propose(4, 7, Unreadable), host(event.replace("later\"", "turnEnded\",\"seat\":0,\"new\":1")))
        assertEquals(Bye(Parting.Unreadable, 3), readToGuest("""{"t":"bye","why":"later","protocol":3}""".encodeUtf8()))
    }

    @Test
    fun `anything else is unreadable, and nothing throws`() {
        val broken = listOf(
            "",
            "null",
            "[]",
            "{",
            """{"t":"later"}""",
            """{"t":7}""",
            """{"t":{}}""",
            """{"t":"hello"}""",
            """{"t":"hello","protocol":$PROTOCOL,"wants":"more"}""",
            """{"t":"propose","id":4}""",
            """{"t":"welcome","game":"one","lines":1,"reign":{"term":1,"host":"h"}}""",
            "[".repeat(50_000),
            """{"t":"topic","name":"a","body":"${"x".repeat(MAX_PROPOSAL)}"}""",
        )
        broken.forEach { assertNull(host(it), it.take(50)) }
        assertNull(readToGuest("""{"t":"hello","protocol":$PROTOCOL}""".encodeUtf8()))
        assertNull(readToGuest("[".repeat(500_000).encodeUtf8()))
    }

    /** The JSON library sees to it, with a limit of its own; without that the stack would overflow and end the app. */
    @Test
    fun `what is nested deeper than anything Orrery writes is unreadable, however it is wrapped`() {
        val many = 60_000
        val deep = listOf(
            "[".repeat(many),
            """{"t":""" + "[".repeat(many),
            """{"a":${"[".repeat(many)}""",
            """{"a":""".repeat(many / 5),
            """{"a":${"[".repeat(many)}${"]".repeat(many)},"t":"hello","protocol":${PROTOCOL + 1}}""",
            """{"t":"propose","id":4,"base":7,"wish":{"a":${"[".repeat(many)}""",
        )
        deep.forEach {
            assertNull(host(it), it.take(50))
            assertNull(readToGuest(it.encodeUtf8()), it.take(50))
        }
    }

    @Test
    fun `the longest line fits into a message`() {
        val line = "\"".repeat(MAX_LINE / 2 - 1)
        assertEquals(MAX_LINE.toLong(), lineSize(line))
        assertTrue(Lines(Int.MAX_VALUE, listOf(line)).encode().size <= MAX_MESSAGE)
        assertTrue(Rest(Int.MAX_VALUE, listOf(line), Int.MAX_VALUE).encode().size <= MAX_MESSAGE)
    }

    @Test
    fun `of two that host the higher term counts, and then the id`() {
        assertTrue(Reign(2, "a") > Reign(1, "b"))
        assertTrue(Reign(2, "b") > Reign(2, "a"))
    }
}
