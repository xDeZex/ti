package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.logging.Level
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.IOException
import orrery.app.platform.TimerAlarm
import orrery.catalog.Catalog
import orrery.catalog.RulesetConfig
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.clock.TimerRules
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.event.TimerSet
import orrery.game.log.fold
import orrery.game.score.standings
import orrery.game.setup.nameOf
import orrery.store.ArchiveStatistics
import orrery.store.BattleFile
import orrery.store.Clock
import orrery.store.GameFiles
import orrery.store.Imported
import orrery.store.LeftSight
import orrery.store.SavedGame
import orrery.store.SettingsFile
import orrery.store.TableLook
import orrery.store.Theme
import orrery.store.TimerSignals
import orrery.store.newGameId
import orrery.store.statistics

/** What the screens show and change. Building it resumes where the last process stopped, and reads files. */
class AppState(
    val catalog: Catalog,
    private val files: GameFiles,
    private val settings: SettingsFile,
    battle: BattleFile,
    val clock: Clock,
    /** What chance decides, a new game's id or a faction, is drawn from this. */
    val random: Random,
    /** What the turn timer calls with. */
    val alarm: TimerAlarm,
    /** When the process before this one died of a crash, in epoch milliseconds; 0 when it did not. */
    crashedAt: Long = 0,
) {
    val session = GameSession(files, clock, catalog)
    val navigator: Navigator
    val combat = Combatants(battle)

    /** How the whole app looks. */
    var theme by mutableStateOf(Theme.Night)
        private set

    /** How the table view looks. */
    var table by mutableStateOf(TableLook())
        private set

    /** Who sat where in the game started last; empty before the first. */
    var lastGroup by mutableStateOf(emptyList<Seat>())
        private set

    /** What the game started last was played with; null when that is not known. */
    var lastConfig by mutableStateOf<RulesetConfig?>(null)
        private set

    /** What the turn timer of the game started last allowed; null when it had none. */
    var lastTimer by mutableStateOf<TimerRules?>(null)
        private set

    /** How the turn timer calls on this device. */
    var timerSignals by mutableStateOf(TimerSignals())
        private set

    /** The start followed a crash and no game has been opened since. */
    var afterCrash by mutableStateOf(false)
        private set

    /** Games that failed to open. They stay listed as damaged until their file goes or is replaced. */
    var unopened by mutableStateOf(emptySet<GameId>())
        private set

    /** The game being set up, as setup wrote it down; null when there is none. */
    var setupDraft: String? = null
        private set

    /** The galaxy draft, as the galaxy screen wrote it down; null before the first. */
    var galaxyDraft: String? = null
        private set

    init {
        val last = settings.read()
        theme = last.theme
        lastGroup = last.lastGroup
        lastConfig = last.lastConfig
        table = last.table
        lastTimer = last.lastTimer
        timerSignals = last.timerSignals
        // A start that follows a crash opens no game: what made the app fail, drawing it for one, could do so at every
        // start, and only from Home can the updater be reached. A crash is answered once.
        afterCrash = crashedAt != 0L && crashedAt != last.answeredCrash
        if (afterCrash) {
            settings.update { it.copy(answeredCrash = crashedAt, lastGame = null, lastScreens = null) }
        }
        val resumed = !afterCrash && last.lastGame?.let(::open) == true
        val screens = last.lastScreens?.takeUnless { afterCrash }?.let(Navigator::read) ?: listOf(Screen.Home)
        setupDraft = last.setupDraft
        galaxyDraft = last.galaxyDraft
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

    fun chooseTimerSignals(chosen: TimerSignals) {
        timerSignals = chosen
        settings.update { it.copy(timerSignals = chosen) }
    }

    /** See [orrery.store.Settings.leftSight]. */
    fun keepLeftSight(game: GameId, at: Long) = settings.update { it.copy(leftSight = LeftSight(game, at)) }

    /** When the app left [game], while that is kept. */
    fun leftSight(game: GameId): Long? = settings.read().leftSight?.takeIf { it.game == game }?.at

    fun forgetLeftSight(game: GameId) {
        if (leftSight(game) != null) settings.update { it.copy(leftSight = null) }
    }

    fun keepSetupDraft(draft: String?) {
        setupDraft = draft
        settings.update { it.copy(setupDraft = draft) }
    }

    fun keepGalaxyDraft(draft: String) {
        galaxyDraft = draft
        settings.update { it.copy(galaxyDraft = draft) }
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
            lastConfig = created.ruleset
            lastTimer = events.filterIsInstance<TimerSet>().firstOrNull()?.rules
            settings.update {
                it.copy(lastGroup = created.seats, lastConfig = created.ruleset, lastTimer = lastTimer)
            }
        }
        afterCrash = false
        keepSetupDraft(null)
        navigator.switchTo(Screen.Now)
        return null
    }

    fun openGame(id: GameId) {
        if (!open(id)) return
        afterCrash = false
        navigator.switchTo(Screen.Now)
    }

    private fun open(id: GameId): Boolean = session.open(id).also { if (!it) unopened = unopened + id }

    /** The open game is closed and forgotten before its file goes. [restore] takes this back. */
    suspend fun delete(id: GameId, io: CoroutineDispatcher) {
        if (session.state.value?.id == id) {
            session.close()
            settings.update { it.copy(lastGame = null) }
        }
        withContext(io) { files.trash(id) }
        unopened = unopened - id
    }

    /** Writes the files, so not from the main thread. See [GameFiles.restore]. */
    fun restore(id: GameId): Boolean = files.restore(id)

    /** The deleted game that [restore] can bring back first. Reads files, so not from the main thread. */
    fun lastDeleted(): GameEntry? = files.lastTrashed()?.let { entry(it, files::loadTrashed) }

    /** Writes the files, so not from the main thread. See [GameFiles.export]. */
    fun export(ids: List<GameId>, sink: BufferedSink) = files.export(ids, sink)

    /** Reads and writes files, so not from the main thread. See [GameFiles.import]. */
    fun import(source: BufferedSource): Imported = files.import(source)

    /** A saved game as a list shows it. Reads the file, so not from the main thread. */
    fun savedGame(id: GameId): GameEntry = entry(id, files::load)

    /** [savedGame] for the [copy] of it in an imported file. */
    fun copyOf(id: GameId, copy: ByteString): GameEntry = entry(id) { files.readCopy(it, copy) }

    /**
     * See [GameFiles.replaceWithLonger]; the open game is loaded again. Writes on the main thread, as the session does,
     * so that no tap can come between the file and what is shown.
     */
    fun replaceWithLonger(id: GameId, copy: ByteString): Boolean {
        if (!files.replaceWithLonger(id, copy)) return false
        unopened = unopened - id
        if (session.state.value?.id == id && !session.open(id)) session.close()
        return true
    }

    /** Reads every file, so not from the main thread. See [orrery.store.statistics]. */
    fun statistics(): ArchiveStatistics = files.statistics(catalog)

    /** Neither a game nor anything else that is being worked on is on the screen. */
    val nothingOpen: Boolean get() = navigator.current == Screen.Home || navigator.current == Screen.About

    /** Newest first. Reads every file, so not from the main thread. */
    fun savedGames(): List<GameEntry> = files.ids().sortedByDescending { it.value }.map {
        if (it in unopened) GameEntry(it, game = null, lastPlayed = null) else entry(it, files::load)
    }

    /** One game that cannot be read must not hide the others, whatever is wrong with it. */
    private fun entry(id: GameId, load: (GameId) -> SavedGame): GameEntry = try {
        val saved = load(id)
        val log = saved.log
        val game = log.liveActs.takeIf { it.isNotEmpty() }?.let { fold(catalog, it) }
        val damaged = saved.readOnly || game == null || game.setup.seats.isEmpty()
        // What a list shows is worked out here once, so that a game it cannot be worked out for is a damaged one.
        game?.standings()
        game?.score?.winner?.let(game::nameOf)
        GameEntry(id, game, log.records.lastOrNull()?.at, damaged)
    } catch (e: Exception) { // A fault nobody has foreseen must not take Home, and with it the updater, away.
        logger.log(Level.SEVERE, "The game ${id.value} cannot be listed", e)
        GameEntry(id, game = null, lastPlayed = null)
    }

    private fun remember(screens: List<Screen>) = settings.update {
        it.copy(lastGame = session.state.value?.id, lastScreens = Navigator.write(screens))
    }
}
