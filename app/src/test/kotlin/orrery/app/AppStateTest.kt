package orrery.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import okio.Path.Companion.toPath
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.catalog.RulesetConfig
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.store.Settings
import orrery.store.SettingsFile
import orrery.store.Theme
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
class AppStateTest {
    private val device = Device()
    private val events = game(seats = 3).log.liveActs.first().events

    @Test
    fun `settings that cannot be saved do not stop a game from starting`() {
        device.fileSystem.createDirectories("/files/settings.json".toPath())
        val app = device.start()
        app.startGame(events)
        assertEquals(Screen.Now, app.navigator.current)
        assertNotNull(app.session.state.value)
    }

    @Test
    fun `a game that cannot be saved is reported, and nothing moves`() {
        val app = device.start()
        app.navigator.open(Screen.Setup)
        device.fileSystem.createDirectories("/files".toPath())
        device.fileSystem.write("/files/games".toPath()) { writeUtf8("in the way") }
        assertNotNull(app.startGame(events))
        assertEquals(Screen.Setup, app.navigator.current)
        assertNull(app.session.state.value)
    }

    @Test
    fun `a second tap on start makes no second game`() {
        val app = device.start()
        app.navigator.open(Screen.Setup)
        assertNull(app.startGame(events))
        assertNull(app.startGame(events))
        assertEquals(1, app.savedGames().size)
        assertEquals(Screen.Now, app.navigator.current)
    }

    @Test
    fun `a start that failed can be tried again, and a later game from home starts`() {
        val app = device.start()
        app.navigator.open(Screen.Setup)
        device.fileSystem.createDirectories("/files".toPath())
        device.fileSystem.write("/files/games".toPath()) { writeUtf8("in the way") }
        assertNotNull(app.startGame(events))
        device.fileSystem.delete("/files/games".toPath())
        assertNull(app.startGame(events))
        assertEquals(1, app.savedGames().size)

        app.navigator.home()
        app.navigator.open(Screen.Setup)
        device.clock.time += 60_000
        assertNull(app.startGame(events))
        assertEquals(2, app.savedGames().size)
    }

    @Test
    fun `the chosen theme is still there after a restart`() {
        assertEquals(Theme.Night, device.start().theme)
        device.start().chooseTheme(Theme.Day)
        assertEquals(Theme.Day, device.start().theme)
    }

    @Test
    fun `the seats of the game started last are still there after a restart`() {
        assertEquals(emptyList(), device.start().lastGroup)
        device.start().startGame(events)
        assertEquals(listOf("Anna", "Ben", "Cleo"), device.start().lastGroup.map { it.name })
    }

    @Test
    fun `the options of the game started last are still there after a restart`() {
        val config = RulesetConfig(pok = true, thundersEdge = true, vpTarget = 14, galacticEvents = emptySet())
        assertNull(device.start().lastConfig)
        device.start().startGame(createGame(defaultSeats(3), config, SeatId(0)))
        assertEquals(config, device.start().lastConfig)
    }

    /** Saves a game, then adds one file that cannot be read and one without a single act. */
    private fun brokenGames() {
        device.start().startGame(events)
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        device.fileSystem.write("/files/games/empty.jsonl".toPath()) {
            writeUtf8("{\"schema\":1,\"gameId\":\"empty\"}\n")
        }
    }

    @Test
    fun `a game that cannot be read is listed beside the others`() {
        brokenGames()
        val games = device.start().savedGames()
        assertEquals(3, games.size)
        assertEquals(2, games.count { it.game == null })
    }

    @Test
    fun `a game without an act does not open`() {
        brokenGames()
        val app = device.start()
        app.openGame(GameId("empty"))
        app.openGame(GameId("unreadable"))
        assertNull(app.session.state.value?.takeIf { it.id.value in listOf("empty", "unreadable") })
    }

    @Test
    fun `a start whose last game cannot be read lands at home`() {
        brokenGames()
        val settings = SettingsFile(device.fileSystem, "/files/settings.json".toPath())
        for (id in listOf("unreadable", "empty")) {
            settings.write(Settings(lastGame = GameId(id), lastScreens = Navigator.write(listOf(Screen.Now))))
            val app = device.start()
            assertNull(app.session.state.value)
            assertEquals(Screen.Home, app.navigator.current)
        }
    }
}
