package orrery.store

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import orrery.game.GameId
import orrery.game.Seat

/** Night is the look; Day is for lamp glare on a screen that lies flat. */
@Serializable
enum class Theme {
    @SerialName("night")
    Night,

    @SerialName("day")
    Day,
}

/**
 * @property lastUpdateCheck when an update check last succeeded, in epoch milliseconds; 0 for never
 * @property lastGame the game that was open
 * @property lastScreens the screens that were open, as the app wrote them down
 * @property lastGroup the seats of the game that was started last
 */
@Serializable
data class Settings(
    val lastUpdateCheck: Long = 0,
    val lastGame: GameId? = null,
    val lastScreens: String? = null,
    val theme: Theme = Theme.Night,
    val lastGroup: List<Seat> = emptyList(),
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

    /** Replaces the file in one step, so a killed process leaves the old or the new one whole. */
    fun write(settings: Settings) {
        val directory = checkNotNull(path.parent) { "$path has no directory" }
        val temporary = directory / "${path.name}.tmp"
        fileSystem.createDirectories(directory)
        fileSystem.write(temporary) { writeUtf8(json.encodeToString(settings)) }
        fileSystem.atomicMove(temporary, path)
    }

    private companion object {
        // A value a newer app chose, such as a theme, falls back to its default alone, not every setting with it.
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}
