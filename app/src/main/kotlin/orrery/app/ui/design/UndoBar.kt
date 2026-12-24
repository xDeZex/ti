package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Below this the two stand under each other, or neither could be read. */
private val NarrowWidth = 280.dp

/**
 * Always in sight: undo replaces every "are you sure". [undo] and [redo] name the act, null when there is none. When
 * another device has put another act there ([theirs]) it takes no taps for a moment; one's own taps may be quick.
 */
@Composable
fun UndoBar(
    undo: String?,
    redo: String?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    theirs: Boolean = LocalTheirs.current,
) {
    val busy = rememberGuard(undo to redo, if (theirs) THEIRS_MILLIS else 0)
    BoxWithConstraints(modifier.fillMaxWidth().deaf(busy).grouped().padding(horizontal = sideMargin() - 8.dp)) {
        if (maxWidth < NarrowWidth) {
            Column {
                Step("Undo", OrreryIcons.Undo, undo, onUndo, Modifier)
                Step("Redo", OrreryIcons.Redo, redo, onRedo, Modifier)
            }
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                // One that names no act is short; the other then has the rest of the width.
                fun share(act: String?) = if (act == null) Modifier else Modifier.weight(1f, fill = false)
                Step("Undo", OrreryIcons.Undo, undo, onUndo, share(undo))
                Step("Redo", OrreryIcons.Redo, redo, onRedo, share(redo))
            }
        }
    }
}

@Composable
private fun Step(verb: String, icon: ImageVector, act: String?, onClick: () -> Unit, modifier: Modifier) {
    TextButton(
        onClick,
        modifier.tappable(),
        enabled = act != null,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Fitted(if (act == null) verb else "$verb: $act", MaterialTheme.typography.titleMedium)
    }
}

/**
 * [text] in at most two lines. What does not fit goes out of its middle: the end says what was done, and of two things
 * the second. TalkBack still says all of it.
 */
@Composable
private fun Fitted(text: String, style: TextStyle) = BoxWithConstraints {
    val measurer = rememberTextMeasurer()
    val room = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
    val shown = remember(text, style, room, measurer) {
        shortened(text) { !measurer.measure(it, style, maxLines = 2, constraints = room).hasVisualOverflow }
    }
    Text(
        shown,
        if (shown == text) Modifier else Modifier.semantics { contentDescription = text },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = style,
    )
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
