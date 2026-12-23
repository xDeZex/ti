package orrery.app

import android.provider.Settings
import android.view.Window
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.math.min
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** How long a game is left alone before its window dims. */
private val DIM_AFTER = 2.minutes

/** The window brightness of a dimmed game, from 0, the screen's lowest, to 1. */
private const val DIMMED = 0.05f

private val LocalTouched = staticCompositionLocalOf<() -> Unit> { {} }

/** Tells [StayAwake] of a touch in a window of its own above the game, a dialog's. */
@Composable
fun Modifier.wakesOnTouch(): Modifier = onTouch(LocalTouched.current)

/** Sees every touch before the content does and takes none of them. */
private fun Modifier.onTouch(touched: () -> Unit): Modifier = pointerInput(touched) {
    awaitPointerEventScope {
        while (true) {
            // A finger that moves has been seen going down and will be seen going up.
            if (awaitPointerEvent(PointerEventPass.Initial).type != PointerEventType.Move) touched()
        }
    }
}

/**
 * Keeps the screen on while [content] is shown, and dims the window when it has not been touched for [DIM_AFTER].
 * A touch, or the window gaining or losing focus (a dialog, another app and back), restores the brightness.
 */
@Composable
fun StayAwake(content: @Composable () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    // None in a preview.
    val window = LocalActivity.current?.window
    val windowInfo = LocalWindowInfo.current
    var touches by remember { mutableIntStateOf(0) }
    val touched = remember<() -> Unit> { { touches++ } }

    DisposableEffect(view, window) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            window?.brightness = BRIGHTNESS_OVERRIDE_NONE
        }
    }
    LaunchedEffect(window, windowInfo) {
        snapshotFlow { touches to windowInfo.isWindowFocused }.collectLatest {
            window?.brightness = BRIGHTNESS_OVERRIDE_NONE
            delay(DIM_AFTER)
            // Never brighter than the user has the screen. The setting runs from 1 to 255; unread, it counts as lowest.
            val users = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 1)
            window?.brightness = min(DIMMED, ((users - 1) / 254f).coerceAtLeast(0f))
        }
    }

    CompositionLocalProvider(LocalTouched provides touched) {
        Box(Modifier.fillMaxSize().onTouch(touched)) { content() }
    }
}

private var Window.brightness: Float
    get() = attributes.screenBrightness
    set(value) {
        attributes = attributes.apply { screenBrightness = value }
    }
