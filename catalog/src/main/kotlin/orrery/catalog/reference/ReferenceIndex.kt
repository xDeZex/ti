package orrery.catalog.reference

import java.text.Normalizer
import orrery.catalog.Box

/** Text prepared for matching: lower case, no accents, every other sign a space. */
private fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")
    .lowercase()
    .replace("'", "")
    .replace("’", "")
    .replace(Regex("[^a-z0-9]+"), " ")
    .trim()

private class Indexed(val entry: Entry) {
    val title = fold(entry.title)
    val joinedTitle = title.replace(" ", "")
    val text = fold(
        buildString {
            append(entry.title).append(' ').append(entry.subtitle)
            entry.details.forEach { section ->
                append(' ').append(section.title.orEmpty())
                section.lines.forEach { append(' ').append(it) }
            }
        },
    )
}

/** Search over a fixed set of entries. Text is prepared once, so a query is cheap enough for every key press. */
class ReferenceIndex(entries: List<Entry>) {
    private val indexed = entries
        .sortedWith(compareBy({ it.kind }, { it.order }, { it.title.lowercase() }, { it.older }))
        .map(::Indexed)

    /**
     * Entries holding every word of [query], those named like it first. A blank query lists everything.
     * [kind] and [box] narrow the result.
     */
    fun search(query: String, kind: EntryKind? = null, box: Box? = null): List<Entry> {
        val wanted = fold(query)
        val words = wanted.split(' ').filter { it.isNotEmpty() }
        return indexed
            .filter { (kind == null || it.entry.kind == kind) && (box == null || it.entry.box == box) }
            .mapNotNull { item -> rank(item, wanted, words)?.let { it to item.entry } }
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun rank(item: Indexed, wanted: String, words: List<String>): Int? {
        if (words.isEmpty()) return 0
        val joined = wanted.replace(" ", "")
        return when {
            item.title.startsWith(wanted) || item.joinedTitle.startsWith(joined) -> 0
            words.all { word -> item.title.startsWith(word) || " $word" in item.title } -> 1
            joined in item.joinedTitle -> 2
            words.all { it in item.text } -> 3
            else -> null
        }
    }
}
