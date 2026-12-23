package orrery.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/** @property lastUpdateCheck when an update check last succeeded, in epoch milliseconds; 0 for never */
@Serializable
data class Settings(val lastUpdateCheck: Long = 0)

class SettingsFile(private val fileSystem: FileSystem, private val path: Path) {
    /** Defaults when there is no file yet, or an unreadable one: settings are never worth a crash. */
    fun read(): Settings {
        if (!fileSystem.exists(path)) return Settings()
        return try {
            json.decodeFromString(fileSystem.read(path) { readUtf8() })
        } catch (_: SerializationException) {
            Settings()
        }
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
        val json = Json { ignoreUnknownKeys = true }
    }
}
