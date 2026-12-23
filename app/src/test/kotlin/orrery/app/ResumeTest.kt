package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.testkit.BEN
import orrery.testkit.game

/** What a start does when the last game, or the process before, failed. */
@RunWith(RobolectricTestRunner::class)
class ResumeTest {
    private val device = Device()

    /** A game on the screen of a process that is gone; answers with its id. */
    private fun playing() = device.start(game(seats = 3) { points(BEN, 4) }).session.state.value!!.id

    @Test
    fun `a start whose last game fails lands at home and lists it as damaged`() {
        val id = playing()
        val app = device.start(games = device.failing(id))
        assertEquals(Screen.Home, app.navigator.current)
        assertNull(app.session.state.value)
        val entry = app.savedGames().single()
        assertTrue(entry.damaged)
        assertNull(entry.game)
        // Nothing was deleted: once the fault is gone the game is whole.
        assertNotNull(device.start().savedGames().single().game)
    }

    @Test
    fun `a game that fails when opened by hand stays at home`() {
        val id = playing()
        val app = device.start(games = device.failing(id))
        app.openGame(id)
        assertEquals(Screen.Home, app.navigator.current)
        assertNull(app.session.state.value)
    }

    @Test
    fun `one game that fails does not hide the others`() {
        val id = playing()
        device.clock.time += 60_000
        playing()
        val games = device.start(games = device.failing(id)).savedGames()
        assertEquals(listOf(false, true), games.map { it.damaged })
    }

    @Test
    fun `a start after a crash lands at home with the game still there`() {
        playing()
        val app = device.start(crashedAt = 1_000)
        assertEquals(Screen.Home, app.navigator.current)
        assertNull(app.session.state.value)
        assertNotNull(app.savedGames().single().game)
    }

    @Test
    fun `after a crash, a start following a mere kill still lands at home until a game is opened`() {
        playing()
        device.start(crashedAt = 1_000)
        assertEquals(Screen.Home, device.start().navigator.current)
    }

    @Test
    fun `a crash is answered once, so a game opened by hand is resumed until it crashes again`() {
        val id = playing()
        device.start(crashedAt = 1_000).openGame(id)
        // The same crash is still the last one the system knows of, say after a flat battery.
        assertEquals(Screen.Now, device.start(crashedAt = 1_000).navigator.current)
        assertEquals(Screen.Now, device.start().navigator.current)
        assertEquals(Screen.Home, device.start(crashedAt = 2_000).navigator.current)
    }
}
