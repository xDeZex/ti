package orrery.sync

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.utf8Size

/** The most of anything a device sends to the host but a [Rest]: far above any act a person makes. */
const val MAX_PROPOSAL = 128 * 1024

/** A line of this size, as [lineSize] counts it, still fits into a message with what stands around it. */
const val MAX_LINE = MAX_MESSAGE - 1024

/** More than any evening makes, and few enough for a phone: what a guest accepts, and a host lets the game grow to. */
internal const val MOST_LINES = 200_000
const val MOST_CHARACTERS = 32L * 1024 * 1024

/** What goes into one message of lines, as [lineSize] counts it, unless a single line is longer. */
private const val CHUNK = 256L * 1024

/** Strict, as the files are: a field this app does not know would be lost without a word. */
private val json = Json {
    encodeDefaults = false
    classDiscriminator = TYPE
}
private const val TYPE = "t"

fun Message.encode(): ByteString = when (this) {
    is ToHost -> json.encodeToString(ToHost.serializer(), this)
    is ToGuest -> json.encodeToString(ToGuest.serializer(), this)
}.encodeUtf8()

/** What [line] takes up in a message, where it is a quoted string. */
fun lineSize(line: String): Long = json.encodeToString(line).utf8Size()

/** Whether a game of these [lines] can be shared: each fits into a message, and guests accept as much as they are. */
fun sendable(lines: List<String>): Boolean {
    val sizes = lines.map(::lineSize)
    return sizes.size <= MOST_LINES && sizes.all { it <= MAX_LINE } && sizes.sum() <= MOST_CHARACTERS
}

/** What [make] makes of the lines after the first [from], with the number of those before, so that each fits a message. */
internal fun <T> List<String>.inMessages(from: Int, make: (from: Int, lines: List<String>) -> T): List<T> {
    val messages = mutableListOf<T>()
    var start = from
    while (start < size) {
        var end = start
        var characters = 0L
        do characters += lineSize(this[end++]) while (end < size && characters + lineSize(this[end]) <= CHUNK)
        messages += make(start, subList(start, end).toList())
        start = end
    }
    return messages
}

/** Whether these are lines that can be saved as they are. */
internal fun List<String>.areLines() = isNotEmpty() && all { line ->
    // Half a surrogate pair would be saved as something else than was compared.
    '\n' !in line && Buffer().writeUtf8(line).readUtf8() == line
}

/** Null when the host cannot read it. Of a newer app's message, what it takes to answer is still read. */
fun readToHost(message: ByteString): ToHost? {
    val read = message.read(ToHost.serializer()) { fields, type ->
        when (type) {
            "hello" -> fields.int("protocol").takeIf { it != PROTOCOL }?.let { Hello(it) }
            "propose" -> Propose(fields.int("id"), fields.int("base"), Unreadable)
            else -> null
        }
    }
    return read?.takeIf { it is Rest || message.size <= MAX_PROPOSAL }
}

/** As [readToHost], for a joined device. */
fun readToGuest(message: ByteString): ToGuest? = message.read(ToGuest.serializer()) { fields, type ->
    if (type == "bye") Bye(Parting.Unreadable, fields.int("protocol")) else null
}

private fun <T : Message> ByteString.read(whole: DeserializationStrategy<T>, part: (JsonObject, String) -> T?): T? {
    val text = utf8()
    return try {
        json.decodeFromString(whole, text)
    } catch (_: IllegalArgumentException) { // SerializationException, and whatever else a bad message makes
        try {
            val fields = json.parseToJsonElement(text).jsonObject
            fields[TYPE]?.let { part(fields, it.jsonPrimitive.content) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

private fun JsonObject.int(name: String): Int = requireNotNull(this[name]) { "no $name" }.jsonPrimitive.int
