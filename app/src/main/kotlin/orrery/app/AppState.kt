package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.BufferedSource
import okio.IOException
import orrery.catalog.Catalog
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.log.fold
import orrery.store.ArchiveStatistics
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.Imported
import orrery.store.SavedGame
import orrery.store.SettingsFile
import orrery.store.TableLook
import orrery.store.Theme
import orrery.store.newGameId
import orrery.store.statistics

/** What the screens show and change. Building it resumes where the last process stopped, and reads files. */
class AppState(
    val catalog: Catalog,
    private val files: GameFiles,
    private val settings: SettingsFile,
    val clock: Clock,
    private val random: Random,
) {
    val session = GameSession(files, clock, catalog)
    val navigator: Navigator

    /** How the whole app looks. */
    var theme by mutableStateOf(Theme.Night)
        private set

    /** How the table view looks. */
    var table by mutableStateOf(TableLook())
        private set

    /** Who sat where in the game started last; empty before the first. */
    var lastGroup by mutableStateOf(emptyList<Seat>())
        private set

    init {
        val last = settings.read()
        theme = last.theme
        lastGroup = last.lastGroup
        table = last.table
        val resumed = last.lastGame?.let(session::open) ?: false
        val screens = last.lastScreens?.let(Navigator::read) ?: listOf(Screen.Home)
        navigator = Navigator(
            start = if (resumed) screens else screens.filter { it !is Screen.InGame },
            onChange = ::remember,
        )
    }

    fun chooseTheme(chosen: Theme) {
        theme = chosen
        settings.update { it.copy(theme = chosen) }
    }

    fun chooseTable(chosen: TableLook) {
        table = chosen
        settings.update { it.copy(table = chosen) }
    }

    /** Null when the game has started, else what went wrong, in words; then nothing has changed. */
    fun startGame(events: List<GameEvent>): String? {
        // A second tap on Start: the first has already left setup for its game.
        if (navigator.current is Screen.InGame) return null
        try {
            session.create(newGameId(clock.now(), random), events)
        } catch (e: IOException) {
            return "The game was not saved: ${e.message ?: "the file cannot be written"}."
        }
        events.filterIsInstance<GameCreated>().firstOrNull()?.let { created ->
            lastGroup = created.seats
            settings.update { it.copy(lastGroup = created.seats) }
        }
        navigator.switchTo(Screen.Now)
        return null
    }

    fun openGame(id: GameId) {
        if (session.open(id)) navigator.switchTo(Screen.Now)
    }

    /** The open game is closed and forgotten before its file goes. [restore] takes this back. */
    suspend fun delete(id: GameId, io: CoroutineDispatcher) {
        if (session.state.value?.id == id) {
            session.close()
            settings.update { it.copy(lastGame = null) }
        }
        withContext(io) { files.trash(id) }
    }

    /** Writes the files, so not from the main thread. See [GameFiles.restore]. */
    fun restore(id: GameId): Boolean = files.restore(id)

    /** The deleted game that [restore] can bring back first. Reads files, so not from the main thread. */
    fun lastDeleted(): GameEntry? = files.lastTrashed()?.let { entry(it, files::loadTrashed) }

    /** Writes the files, so not from the main thread. See [GameFiles.export]. */
    fun export(ids: List<GameId>, sink: BufferedSink) = files.export(ids, sink)

    /** Reads and writes files, so not from the main thread. See [GameFiles.import]. */
    fun import(source: BufferedSource): Imported = files.import(source)

    /** Reads every file, so not from the main thread. See [orrery.store.statistics]. */
    fun statistics(): ArchiveStatistics = files.statistics(catalog)

    /** Neither a game nor anything else that is being worked on is on the screen. */
    val nothingOpen: Boolean get() = navigator.current == Screen.Home || navigator.current == Screen.About

    /** Newest first. Reads every file, so not from the main thread. */
    fun savedGames(): List<GameEntry> = files.ids().sortedByDescending { it.value }.map { entry(it, files::load) }

    /** One file that cannot be read must not hide the other games. */
    private fun entry(id: GameId, load: (GameId) -> SavedGame): GameEntry = try {
        val saved = load(id)
        val log = saved.log
        val game = log.liveActs.takeIf { it.isNotEmpty() }?.let { fold(catalog, it) }
        val damaged = saved.readOnly || game == null || game.setup.seats.isEmpty()
        GameEntry(id, game, log.records.lastOrNull()?.at, damaged)
    } catch (_: IOException) {
        GameEntry(id, game = null, lastPlayed = null)
    }

    private fun remember(screens: List<Screen>) = settings.update {
        it.copy(lastGame = session.state.value?.id, lastScreens = Navigator.write(screens))
    }
}
