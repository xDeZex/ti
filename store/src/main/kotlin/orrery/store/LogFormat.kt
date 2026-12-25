package orrery.store

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import orrery.game.GameId
import orrery.game.log.GameLog
import orrery.game.log.Record

/** What a line says that is not the header; null when this app cannot read it. */
fun readRecord(line: String): Record? = try {
    json.decodeFromString<Record>(line)
} catch (_: IllegalArgumentException) { // SerializationException, and whatever else a bad line makes
    null
}

internal const val SCHEMA = 1

private val LINE_BREAK = "\n".encodeUtf8()

@Serializable
internal data class Header(@SerialName("schema") val schema: Int, @SerialName("gameId") val gameId: GameId)

/** Strict: a field this app does not know would be lost from the state, so its line counts as unreadable. */
internal val json = Json {
    encodeDefaults = false
    classDiscriminator = "t"
}

/** For telling where the next log of an export begins, also one that a newer app has added to. */
private val lenient = Json { ignoreUnknownKeys = true }

internal fun whole(lines: List<String>): String = lines.joinToString("") { "$it\n" }

internal fun ByteString.wholeLines(): ByteString = substring(0, lastIndexOf(LINE_BREAK) + 1)

/** Each with its line break; what follows the last one is a line too. */
internal fun ByteString.lines(): List<ByteString> {
    // A large file is read as segments, and every indexOf on those would copy all of it first.
    val flat = toByteArray().toByteString()
    val lines = mutableListOf<ByteString>()
    var start = 0
    while (start < size) {
        val end = flat.indexOf(LINE_BREAK, start).let { if (it < 0) size else it + 1 }
        lines += flat.substring(start, end)
        start = end
    }
    return lines
}

/** The same game under another [id], which stands in its first line. That has to be a header. */
internal fun ByteString.named(id: GameId): ByteString {
    val first = lines().first()
    val header = json.encodeToString(Header(checkNotNull(first.header()).schema, id)) + "\n"
    return Buffer().writeUtf8(header).write(substring(first.size)).readByteString()
}

/** Null when this line is no header: a record has neither of its two fields. */
internal fun ByteString.header(): Header? = try {
    lenient.decodeFromString<Header>(utf8())
} catch (_: IllegalArgumentException) {
    null
}

internal fun Record.toLine() = json.encodeToString(Record.serializer(), this) + "\n"

internal fun BufferedSource.readGame(id: GameId): SavedGame {
    // A line counts once its line break is there: that is written last.
    val lines = readUtf8().split('\n')
    val torn = lines.last().isNotEmpty()
    val records = mutableListOf<Record>()
    var unreadable: Int? = null
    for ((index, line) in lines.dropLast(1).withIndex()) {
        try {
            if (index == 0) {
                if (json.decodeFromString<Header>(line).schema > SCHEMA) unreadable = 1
            } else {
                records += json.decodeFromString<Record>(line)
            }
        } catch (_: IllegalArgumentException) { // SerializationException, and whatever else a bad line makes
            unreadable = index + 1
        }
        if (unreadable != null) break
    }
    if (lines.size == 1) unreadable = 1 // Not even a header.
    return SavedGame(id, GameLog(records), torn, unreadable)
}
