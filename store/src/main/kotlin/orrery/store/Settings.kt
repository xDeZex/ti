package orrery.store

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import orrery.catalog.RulesetConfig
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.TimerRules

/** Night is the look; Day is for lamp glare on a screen that lies flat. */
@Serializable
enum class Theme {
    @SerialName("night")
    Night,

    @SerialName("day")
    Day,
}

/**
 * How the table view lies or stands. [flat] turns every seat to its player around the edges of the screen.
 *
 * @property shift by how many seats, clockwise, the first seat is moved along the edges, to match who sits where
 * @property turn the quarter turns, clockwise, of what stands in the middle
 */
@Serializable
data class TableLook(val flat: Boolean = false, val shift: Int = 0, val turn: Int = 0)

/** How the turn timer calls when an allowance or a bank runs low or out. */
@Serializable
data class TimerSignals(val sound: Boolean = true, val vibration: Boolean = true)

/** The moment [at] when the app went out of sight with [game] on the screen, in epoch milliseconds. */
@Serializable
data class LeftSight(val game: GameId, val at: Long)

/** The table plays on in [game] although [seat] would win it. */
@Serializable
data class PlayingOn(val game: GameId, val seat: SeatId)

/**
 * @property lastUpdateCheck when an update check last succeeded, in epoch milliseconds; 0 for never
 * @property lastGame the game that was open
 * @property lastScreens the screens that were open, as the app wrote them down
 * @property lastGroup the seats of the game that was started last
 * @property lastConfig the boxes, target and galactic events that game was started with; null before the first, and in
 * a file from before they were kept
 * @property answeredCrash when the crash happened that a start last answered by opening no game, in epoch milliseconds;
 * 0 for never
 * @property setupDraft a new game as far as it has been entered, as setup wrote it down
 * @property galaxyDraft the galaxy draft as it stands, as the galaxy screen wrote it down
 * @property lastTimer what the turn timer of the game that was started last allowed; null when it had none
 * @property leftSight kept for a game with a turn timer, as Android may kill the app, until it needs no answer
 * @property playingOn every "Keep playing" that still holds, one for a game at most, so that it is not asked again
 */
@Serializable
data class Settings(
    val lastUpdateCheck: Long = 0,
    val lastGame: GameId? = null,
    val lastScreens: String? = null,
    val theme: Theme = Theme.Night,
    val lastGroup: List<Seat> = emptyList(),
    val table: TableLook = TableLook(),
    val answeredCrash: Long = 0,
    val setupDraft: String? = null,
    val galaxyDraft: String? = null,
    val lastConfig: RulesetConfig? = null,
    val lastTimer: TimerRules? = null,
    val timerSignals: TimerSignals = TimerSignals(),
    val leftSight: LeftSight? = null,
    val playingOn: List<PlayingOn> = emptyList(),
)

/** Use one per file: it keeps changes from different threads from undoing each other. */
class SettingsFile(private val fileSystem: FileSystem, private val path: Path) {
    /** A change that cannot be saved is lost: settings are never worth a crash. */
    fun update(change: (Settings) -> Settings): Unit = synchronized(this) {
        try {
            write(change(read()))
        } catch (_: IOException) {
        }
    }

    /** Defaults when there is no file yet, or an unreadable one: settings are never worth a crash. */
    fun read(): Settings = try {
        json.decodeFromString(fileSystem.read(path) { readUtf8() })
    } catch (_: IOException) {
        Settings()
    } catch (_: SerializationException) {
        Settings()
    }

    /**
     * Replaces the file in one step and on the disk itself, so a killed process or a flat battery leaves the old or the
     * new one whole.
     *
     * @throws okio.IOException when it cannot be saved; the file is then as it was
     */
    fun write(settings: Settings) = fileSystem.replace(path, json.encodeToString(settings))

    private companion object {
        // A value a newer app chose, such as a theme, falls back to its default alone, not every setting with it.
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}
