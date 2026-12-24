package orrery.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import orrery.app.wakesOnTouch
import orrery.game.log.Advice

/**
 * Why the table may not want this, with the way to do it all the same: the cardboard is the truth. It lies over the
 * whole screen on a scrim, which a tap closes; [modifier] is for the sheet itself, at the bottom, clear of the insets.
 * In a window of its own it is turned like what opened it. "Anyway" is not brass, because it is a way past something
 * and never the next act.
 */
@Composable
fun AdviceSheet(advice: List<Advice>, onAnyway: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val cancel by rememberUpdatedState(onCancel)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .pointerInput(Unit) { detectTapGestures { cancel() } },
        )
        // The insets are the screen's sides, so they stay outside the turn.
        TurnedAsOpener(Modifier.matchParentSize().safeDrawingPadding()) {
            Box(Modifier.fillMaxSize()) {
                Surface(
                    Modifier.align(Alignment.BottomCenter).then(modifier).fillMaxWidth().grouped()
                        .semantics { paneTitle = advice.joinToString(" ") { it.text } },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                        advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
                        Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            TextAction("Cancel", onCancel)
                            SecondaryButton("Anyway", onAnyway)
                        }
                    }
                }
            }
        }
    }
}

/**
 * [AdviceSheet] in a window of its own, so that a screen reader is told of it and reaches nothing behind it. The
 * sheet's scrim is the only one.
 */
@Composable
fun AdviceWindow(advice: List<Advice>, onAnyway: () -> Unit, onCancel: () -> Unit) = Dialog(
    onDismissRequest = onCancel,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect { window?.setDimAmount(0f) }
    AdviceSheet(advice, onAnyway, onCancel, Modifier.wakesOnTouch().padding(16.dp).widthIn(max = 560.dp))
}
