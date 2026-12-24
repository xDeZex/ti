package orrery.app.ui.design

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import orrery.app.wakesOnTouch

/**
 * Lies over the screen on a scrim; the cross, back and a tap beside it close it. A window of its own, because what
 * opens it sits inside a scrolling column, and it takes the insets itself so that the keyboard does not cover it.
 * It is turned like what opened it, to face the same player. The [act] stays in reach below what scrolls, under a line
 * and a chevron while there is more to scroll to. A [long] sheet shows these without an act too. The [head] stays in
 * sight above what scrolls. Where the keyboard is up in a low window ([isCrowded]) all but what scrolls makes room.
 */
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    glyph: (@Composable () -> Unit)? = null,
    act: (@Composable () -> Unit)? = null,
    long: Boolean = act != null,
    head: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Read in here: the keyboard comes up in this window.
        val crowded = isCrowded()
        Box(Modifier.fillMaxSize().wakesOnTouch(), contentAlignment = Alignment.Center) {
            // The window fills the screen, so the platform sees no tap outside it.
            Box(Modifier.matchParentSize().pointerInput(onClose) { detectTapGestures { onClose() } })
            // The insets are the screen's sides, so they stay outside the turn.
            val edge = if (crowded) 4.dp else 16.dp
            TurnedAsOpener(Modifier.safeDrawingPadding().padding(edge)) {
                Surface(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().grouped(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = edge), Arrangement.spacedBy(8.dp)) {
                        if (!crowded) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                glyph?.invoke()
                                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                IconAction(OrreryIcons.Close, "Close", onClose)
                            }
                            head?.invoke()
                        }
                        val scroll = rememberScrollState()
                        Column(
                            Modifier.weight(1f, fill = false).verticalScroll(scroll),
                            Arrangement.spacedBy(if (crowded) 8.dp else 16.dp),
                            content = content,
                        )
                        if (long && !crowded) {
                            // Its height is always there, so that nothing moves as the end is reached.
                            Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.TopCenter) {
                                if (scroll.canScrollForward) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    Icon(OrreryIcons.ChevronDown, null, Modifier.size(16.dp))
                                }
                            }
                        }
                        if (!crowded) act?.invoke()
                    }
                }
            }
        }
    }
}
