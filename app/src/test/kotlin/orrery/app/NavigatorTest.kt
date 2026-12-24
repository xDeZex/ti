package orrery.app

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/** The back stack is saved with the settings, so what one release wrote the next one reads, and the one before may. */
class NavigatorTest {
    @Test
    fun `what earlier releases saved is still read`() {
        val saved = """[{"type":"home"},{"type":"now"},{"type":"players"},{"type":"reference"}]"""
        assertEquals(listOf(Screen.Home, Screen.Now, Screen.Players, Screen.Reference), Navigator.read(saved))
        // And written as before, for a release before this one.
        assertEquals(saved, Navigator.write(listOf(Screen.Home, Screen.Now, Screen.Players, Screen.Reference)))
    }

    @Test
    fun `an entry reached from a sheet is saved with its faction and seat`() {
        val screens = listOf(Screen.Home, Screen.Now, Screen.Players, Screen.FactionEntry("sol", 1))
        assertEquals(screens, Navigator.read(Navigator.write(screens)))
    }

    @Test
    fun `what cannot be read is nothing, not a failure`() {
        listOf(
            """[{"type":"home"},{"type":"a screen of a later release"}]""",
            """[{"type":"faction-entry"}]""",
            """[{"type":"faction-entry","faction":"sol","seat":"first"}]""",
            """[{"type":"reference","entry":"sol"}]""",
            "[{}]",
            "{nonsense",
            "",
        ).forEach { assertNull(Navigator.read(it), it) }
    }
}
