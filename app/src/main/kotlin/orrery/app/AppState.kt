package orrery.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.logging.Level
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.holdForBattle
import orrery.game.clock.releaseFromBattle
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
import orrery.store.MembershipFile
import orrery.store.PlayingOn
import orrery.store.SavedGame
import orrery.store.SettingsFile
import orrery.store.TableLook
import orrery.store.Theme
import orrery.store.TimerSignals
import orrery.store.newGameId
import orrery.store.statistics
import orrery.sync.Invitation
import orrery.sync.InvitationLink

/** So many that no two states of a battle ever have the same. */
private const val BATTLE_ID_BYTES = 8

/** What the screens show and change. Building it resumes where the last process stopped, and reads files. */
class AppState(
    val catalog: Catalog,
    private val files: GameFiles,
    /** What this device is to the games that are shared; see [Sharing]. */
    private val members: MembershipFile,
    private val settings: SettingsFile,
    battle: BattleFile,
    /** Where the sides entered on the odds are kept. */
    sides: BattleFile,
    /** Where the battles are kept that can be brought back. */
    aside: BattleFile,
    /** Where the battle of each shared game is kept. */
    sharedBattle: (GameId) -> BattleFile,
    /** The device's own; see [AppState.clock]. */
    clock: Clock,
    /** What chance decides, a new game's id or a faction, is drawn from this. */
    val random: Random,
    /** What the turn timer calls with. */
    val alarm: TimerAlarm,
    /** When the process before this one died of a crash, in epoch milliseconds; 0 when it did not. */
    crashedAt: Long = 0,
    /** Null where no game can be shared. */
    means: SharingMeans? = null,
) {
    private val device = clock

    /** The device's time, and the host's while the open game is one that another device hosts. */
    val clock: Clock = if (means == null) clock else Clock { clock.now() + sharedOffset() }
    val session = GameSession(files, this.clock, catalog)
    val nearby: Nearby = means?.nearby ?: Nearby.None
    val combat = Combatants(
        battle,
        sides,
        aside,
        means?.takeIf {
            it.battles
        }?.let {
            SharedBattles(
                catalog,
                { session.state.value?.game },
                sharedBattle,
                id = { it.secret(BATTLE_ID_BYTES).hex() },
                tell = session::tell,
                withdraw = session::withdraw,
            )
        },
    )
    val sharing =
        Sharing(
            session,
            files,
            members,
            device,
            clock = this.clock,
            means = means,
            combat = combat,
            onJoined = ::joined,
        )

    /** When the game waits for a player of this device; null while it does not. */
    val calls: StateFlow<Call?> =
        means?.let { callsOf(session.state, sharing.claims, combat.shared, it.scope) } ?: MutableStateFlow(null)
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

    /** What the game started last was played with; null when that is not known. */
    var lastConfig by mutableStateOf<RulesetConfig?>(null)
        private set

    /** What the turn timer of the game started last allowed; null when it had none. */
    var lastTimer by mutableStateOf<TimerRules?>(null)
        private set

    /** How the turn timer calls on this device. */
    var timerSignals by mutableStateOf(TimerSignals())
        private set

    /** Where the table has said "Keep playing". */
    var playingOn by mutableStateOf(emptyList<PlayingOn>())
        private set

    /** The start followed a crash and no game has been opened since. */
    var afterCrash by mutableStateOf(false)
        private set

    /** Games that failed to open. They stay listed as damaged until their file goes or is replaced. */
    var unopened by mutableStateOf(emptySet<GameId>())
        private set

    /** What a link asked of this app, until the player has answered; see [invite]. */
    var invitation by mutableStateOf<InvitationLink?>(null)
        private set

    /** The game being set up, as setup wrote it down; null when there is none. */
    var setupDraft: String? = null
        private set

    /** The galaxy draft, as the galaxy screen wrote it down; null before the first. */
    var galaxyDraft: String? = null
        private set

    init {
        // The turn clock stops by itself while a battle is fought, by an act that joined devices of any version read.
        combat.onFought = { game, fought ->
            if (session.state.value?.id == game) {
                session.perform { if (fought) holdForBattle() else releaseFromBattle() }
            }
        }
        val last = settings.read()
        theme = last.theme
        lastGroup = last.lastGroup
        lastConfig = last.lastConfig
        table = last.table
        lastTimer = last.lastTimer
        timerSignals = last.timerSignals
        playingOn = last.playingOn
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
            onChange = { remember(it) },
        )
    }

    /**
     * A link was opened. Anyone may have written it, so nothing comes of it before the player says so. Only the game
     * that is followed already is just shown: its link ends nothing, and may know where a lost host is now.
     */
    fun invite(link: String) {
        val read = InvitationLink.read(link) ?: return
        if (read is Invitation && sharing.follows(read.code)) {
            invitation = null
            if (navigator.current !is Screen.InGame) showGame()
            sharing.join(read.addresses, read.code.toString())
        } else {
            invitation = read
        }
    }

    /** The answer to [invitation], yes or no, has been given. */
    fun answerInvitation() {
        invitation = null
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

    /** The table plays on although [seat] would win [game]; null when that no longer holds. */
    fun playOn(game: GameId, seat: SeatId?) {
        playingOn = playingOn.filter { it.game != game } + listOfNotNull(seat?.let { PlayingOn(game, it) })
        settings.update { it.copy(playingOn = playingOn) }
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
            // The new game is this device's own, also while the open one goes by another's time.
            val now = device.now()
            val id = newGameId(now, random)
            noteSharing { members.started(id) }
            session.create(id, events, at = now)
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

    private fun sharedOffset(): Long = sharing.offset

    fun openGame(id: GameId) {
        // A shared game is only gone back to: opening it again would end the sharing.
        val shared = session.shared != null && session.state.value?.id == id
        if (!shared && !open(id)) return
        afterCrash = false
        navigator.switchTo(Screen.Now)
    }

    /** To Now of the open game, if there is one. */
    fun showGame() {
        if (session.state.value != null) navigator.switchTo(Screen.Now)
    }

    /** The game [id] of another device has been opened. One that was open before is left on the screen it is on. */
    private fun joined(id: GameId, wasOpen: Boolean) {
        afterCrash = false
        unopened = unopened - id
        if (!wasOpen || navigator.current !is Screen.InGame) navigator.switchTo(Screen.Now)
    }

    private fun open(id: GameId): Boolean = sharing.open(id).also { if (!it) unopened = unopened + id }

    /** To New game, filled in with [form], and the open game, which is to be set up anew, to the deleted ones. */
    suspend fun setUpAgain(form: String, io: CoroutineDispatcher) {
        val id = session.state.value?.id ?: return
        keepSetupDraft(form)
        navigator.home()
        navigator.open(Screen.Setup)
        try {
            delete(id, io)
        } catch (e: IOException) {
            logger.log(Level.WARNING, "The game that is set up again could not be deleted, and stays in the list", e)
        }
    }

    /** The open game is closed and forgotten before its file goes. [restore] takes this back. */
    suspend fun delete(id: GameId, io: CoroutineDispatcher) {
        if (session.state.value?.id == id) {
            session.close()
            settings.update { it.copy(lastGame = null) }
        }
        withContext(io) {
            files.trash(id)
            noteSharing { members.trashed(id) }
        }
        val left = combat.remove(id)
        withContext(io) { left() }
        unopened = unopened - id
        if (playingOn.any { it.game == id }) playOn(id, null)
    }

    /** For what no game is worth stopping for: at worst one is taken for another device's, which one tap mends. */
    private fun noteSharing(note: () -> Unit) = try {
        note()
    } catch (e: IOException) {
        logger.log(Level.WARNING, "What this device is to a game is not saved", e)
    }

    /** Writes the files, so not from the main thread. See [GameFiles.restore]. */
    fun restore(id: GameId): Boolean {
        // First, or a copy of another device's game would come back as this one's own. Beside a game of its id it comes
        // back as another game, which is.
        if (id !in files.ids()) members.restored(id)
        return files.restore(id)
    }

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
        if (session.state.value?.id == id && !sharing.open(id)) session.close()
        return true
    }

    /** Over [games] as [savedGames] gave them, so that no file is read twice. See [orrery.store.statistics]. */
    fun statistics(games: List<GameEntry>): ArchiveStatistics {
        val whole = games.filterNot { it.damaged }.associate { it.id to it.game }
        return files.statistics(catalog) { whole[it] }
    }

    /**
     * Nothing that is being worked on, a game above all, is on the screen, and no other device could be connected.
     */
    val nothingOpen: Boolean get() = nothingOnScreen && !sharing.busy

    /** As [nothingOpen], for somebody who knows that closing the app cuts the other devices off. */
    val nothingOnScreen: Boolean get() = navigator.current == Screen.Home || navigator.current == Screen.About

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
        // A start shows no odds that nobody asked for.
        val kept = screens.takeWhile { screen -> screen != Screen.Odds && screen != Screen.HomeOdds }
        it.copy(lastGame = session.state.value?.id, lastScreens = Navigator.write(kept))
    }
}
