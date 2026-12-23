package orrery.app

import kotlin.random.Random
import orrery.app.ui.home.GameEntry
import orrery.catalog.Catalog
import orrery.game.GameId
import orrery.game.event.GameEvent
import orrery.game.log.fold
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.SettingsFile
import orrery.store.newGameId

/** What the screens show and change. Building it resumes where the last process stopped, and reads files. */
class AppState(
    val catalog: Catalog,
    private val files: GameFiles,
    private val settings: SettingsFile,
    private val clock: Clock,
    private val random: Random,
) {
    val session = GameSession(files, clock, catalog)
    val navigator: Navigator

    init {
        val last = settings.read()
        val resumed = last.lastGame?.let(session::open) ?: false
        val screens = last.lastScreens?.let(Navigator::read) ?: listOf(Screen.Home)
        navigator = Navigator(
            start = if (resumed) screens else screens.filter { it !is Screen.InGame },
            onChange = ::remember,
        )
    }

    fun startGame(events: List<GameEvent>) {
        session.create(newGameId(clock.now(), random), events)
        navigator.switchTo(Screen.Now)
    }

    fun openGame(id: GameId) {
        if (session.open(id)) navigator.switchTo(Screen.Now)
    }

    /** Newest first. Reads every file, so not from the main thread. */
    fun savedGames(): List<GameEntry> = files.ids().sortedByDescending { it.value }.map { id ->
        val saved = files.load(id)
        GameEntry(id, fold(catalog, saved.log.liveActs), saved.log.records.lastOrNull()?.at)
    }

    private fun remember(screens: List<Screen>) = settings.update {
        it.copy(lastGame = session.state.value?.id, lastScreens = Navigator.write(screens))
    }
}
