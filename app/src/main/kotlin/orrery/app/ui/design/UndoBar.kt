package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Below this the two stand under each other, or neither could be read. */
private val NarrowWidth = 280.dp

/** Below this there is no room for the act, only for the word under its icon. */
private val SliverWidth = 130.dp

/**
 * Always in sight: undo replaces every "are you sure". [undo] and [redo] name the act, null when there is none. The
 * players' [names] are what gives way first where the act has too little room. When another device has put another act
 * there ([theirs]) it takes no taps for a moment; one's own taps may be quick.
 */
@Composable
fun UndoBar(
    undo: String?,
    redo: String?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    names: List<String> = emptyList(),
    theirs: Boolean = LocalTheirs.current,
) {
    val busy = rememberGuard(undo to redo, if (theirs) THEIRS_MILLIS else 0)
    BoxWithConstraints(modifier.fillMaxWidth().deaf(busy).grouped().padding(horizontal = sideMargin() - 8.dp)) {
        if (maxWidth < SliverWidth) {
            FlowRow {
                Sliver("Undo", OrreryIcons.Undo, undo, onUndo)
                Sliver("Redo", OrreryIcons.Redo, redo, onRedo)
            }
        } else if (maxWidth < NarrowWidth) {
            Column {
                Step("Undo", OrreryIcons.Undo, undo, onUndo, Modifier, names)
                Step("Redo", OrreryIcons.Redo, redo, onRedo, Modifier, names)
            }
        } else if (maxWidth < NarrowWidth * LocalDensity.current.fontScale) {
            // Two halves would each be too narrow for a name, so one of them is only said.
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                if (undo != null || redo == null) {
                    Step("Undo", OrreryIcons.Undo, undo, onUndo, Modifier.weight(1f, fill = false), names)
                    Sliver("Redo", OrreryIcons.Redo, redo, onRedo)
                } else {
                    Sliver("Undo", OrreryIcons.Undo, undo, onUndo)
                    Step("Redo", OrreryIcons.Redo, redo, onRedo, Modifier.weight(1f, fill = false), names)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                // One that names no act is short; the other then has the rest of the width.
                fun share(act: String?) = if (act == null) Modifier else Modifier.weight(1f, fill = false)
                Step("Undo", OrreryIcons.Undo, undo, onUndo, share(undo), names)
                Step("Redo", OrreryIcons.Redo, redo, onRedo, share(redo), names)
            }
        }
    }
}

/** What it takes back is only said, not written. */
@Composable
private fun Sliver(verb: String, icon: ImageVector, act: String?, onClick: () -> Unit) = TextButton(
    onClick,
    Modifier.tappable().semantics { if (act != null) contentDescription = "$verb: $act" },
    enabled = act != null,
    // The round ends of the usual shape would cut into the word.
    shape = MaterialTheme.shapes.small,
    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    contentPadding = PaddingValues(horizontal = 2.dp),
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Text(verb, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Step(
    verb: String,
    icon: ImageVector,
    act: String?,
    onClick: () -> Unit,
    modifier: Modifier,
    names: List<String>,
) {
    TextButton(
        onClick,
        modifier.tappable(),
        enabled = act != null,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Fitted(if (act == null) verb else "$verb: $act", names, MaterialTheme.typography.titleMedium)
    }
}

/**
 * [text] in at most two lines. Where it does not fit, the players' [names] in it are written shorter, then all of it
 * smaller. Then what followed from the act is left out, and what still does not fit goes out of its middle, after the name it starts with: whose act it was, and at the
 * end what was done and to whom. TalkBack still says all of it.
 */
@Composable
private fun Fitted(text: String, names: List<String>, style: TextStyle) = BoxWithConstraints {
    val measurer = rememberTextMeasurer()
    val room = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
    // Only enlarged text has size to spare.
    val shares = if (LocalDensity.current.fontScale > 1f) SHARES else SHARES.take(1)
    val (shown, size) = remember(text, names, style, room, measurer, shares) {
        val sizes = shares.map { style.copy(fontSize = style.fontSize * it, lineHeight = style.lineHeight * it) }
        fitted(text, names, sizes) { said, size ->
            !measurer.measure(said, size, maxLines = 2, constraints = room).hasVisualOverflow
        }
    }
    Text(
        shown,
        if (shown == text) Modifier else Modifier.semantics { contentDescription = text },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = size,
    )
}

/** How small enlarged words get before any of them is left out. */
private val SHARES = listOf(1f, 0.85f, 0.7f)

/** What of [text] is written, and in which of the [styles], the largest first. */
private fun fitted(
    text: String,
    names: List<String>,
    styles: List<TextStyle>,
    fits: (String, TextStyle) -> Boolean,
): Pair<String, TextStyle> {
    // The longest first: one name may be a part of another.
    val long = names.sortedByDescending { it.length }
    val forms = long.associateWith { shorter(it, names) }
    val written = (0..SHORTEST).map { level ->
        long.fold(text) { said, name ->
            said.replace(name, forms.getValue(name).let { it[minOf(level, it.lastIndex)] })
        }
    }
    styles.forEach { style -> written.firstOrNull { fits(it, style) }?.let { return it to style } }
    val style = styles.last()
    val least = written.last()
    // What followed from the act stands after a comma, and goes before the act itself loses a word.
    val first = "${least.substringBefore(", ")}, …"
    if (", " in least && fits(first, style)) return first to style
    // "Undo: " and the name that follows it, which the cut leaves alone.
    val after = least.indexOf(": ") + 2
    val whose = long.flatMap(forms::getValue).filter { least.startsWith(it, after) }.minByOrNull { it.length }
    if (whose != null) {
        val kept = least.take(after + whose.length)
        val rest = least.drop(kept.length)
        if (rest.isNotEmpty()) {
            val cut = shortened(rest) { fits(kept + it, style) }
            // With no room for a whole word at its end, what was done would be lost.
            val whole = cut == rest || rest.endsWith(" " + cut.substringAfter('…'))
            if (whole && fits(kept + cut, style)) return kept + cut to style
        }
    }
    return shortened(least) { fits(it, style) } to style
}

private const val SHORTEST = 2

/**
 * How [name] is written where room runs out, the fullest first: whole, then with its last part as an initial, then its
 * first word alone where no other of the [names] has that too.
 */
private fun shorter(name: String, names: List<String>): List<String> {
    val cut = if (' ' in name) ' ' else '-'
    val last = name.substringAfterLast(cut, "").take(1)
    // Only a letter reads as an initial, not the number of "Player 2".
    val initialed = if (last.any(Char::isLetter)) "${name.substringBefore(cut)}$cut$last." else name
    val first = name.substringBefore(' ')
    val alone = first.takeIf { names.count { it.substringBefore(' ') == first } == 1 }
    return listOfNotNull(name, initialed, alone).fold(emptyList()) { forms, form ->
        if (forms.isEmpty() || form.length < forms.last().length) forms + form else forms
    }
}

/**
 * The longest that [fits] of [text] with a part of its middle left out; the end keeps the larger share. It is cut between
 * words, unless that leaves none.
 */
private fun shortened(text: String, fits: (String) -> Boolean): String {
    if (fits(text)) return text

    fun keeping(count: Int): String {
        val start = count * 2 / 5
        val end = text.length - (count - start)
        val head = text.take(start)
        val tail = text.drop(end)
        val whole = if (text[start] == ' ') head else head.substringBeforeLast(' ', head)
        val words = if (end > 0 && text[end - 1] == ' ') tail else tail.substringAfter(' ', tail)
        return whole.trimEnd() + "…" + words.trimStart()
    }

    var low = 0
    var high = text.length - 1
    while (low < high) {
        val middle = (low + high + 1) / 2
        if (fits(keeping(middle))) low = middle else high = middle - 1
    }
    return keeping(low)
}
