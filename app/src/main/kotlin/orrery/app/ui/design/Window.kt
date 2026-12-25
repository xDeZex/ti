package orrery.app.ui.design

import android.content.res.Configuration
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

private val ExpandedWidth = 840.dp

/** Below this, as on a phone on its side, a tablet's type and a bar at the bottom leave nothing to read. */
private val LowHeight = 480.dp

/** Whether the window has room for two panes; its size decides, never the kind of device. */
val LocalExpanded = compositionLocalOf { false }

/** Whether the way around a game stands beside the content: in an expanded window, and in a wide one that is low. */
val LocalRail = compositionLocalOf { false }

/** Whether the window is too low to stack things in, as that of a phone on its side. */
val LocalLow = compositionLocalOf { false }

/** Whether the keyboard is up in a low window: what it leaves has room for the field alone, and for no bar or dock. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun isCrowded(): Boolean = WindowInsets.isImeVisible && LocalLow.current

/**
 * Whether the keyboard on the screen is up, which takes the room of a dock and goes away again. With a keyboard of keys
 * the system may show a strip in its place that stays, so nothing may wait for that to go.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun isTyping(): Boolean {
    val keys = LocalConfiguration.current
    val hasKeys = keys.keyboard == Configuration.KEYBOARD_QWERTY &&
        keys.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
    return WindowInsets.isImeVisible && !hasKeys
}

/** See [touchTarget]. */
internal val LocalTouchTarget = compositionLocalOf { 48.dp }

/** The whole window. Everything below it can read [LocalExpanded], [LocalLow] and [LocalRail]. */
@Composable
fun Window(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints {
            val low = maxHeight < LowHeight
            val expanded = maxWidth >= ExpandedWidth && !low
            CompositionLocalProvider(
                LocalExpanded provides expanded,
                // A part of a tablet that counts as a window of its own is still a tablet's.
                LocalTouchTarget provides if (expanded) 64.dp else LocalTouchTarget.current,
                LocalLow provides low,
                LocalRail provides (expanded || (low && maxWidth > maxHeight)),
                content = content,
            )
        }
    }
}
