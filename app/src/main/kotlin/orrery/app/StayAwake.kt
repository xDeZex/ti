package orrery.app

import android.annotation.SuppressLint
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.min
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** How long a game is left alone before its window dims. */
private val DIM_AFTER = 2.minutes

/** The window brightness of a dimmed game, from 0, the screen's lowest, to 1. */
internal const val DIMMED = 0.05f

/** That of a screen that lies on the table to be read from every seat. */
internal const val DIMMED_TABLE = 0.3f

/** What [StayAwake] is told from within the game. */
internal class Awake {
    var touches by mutableIntStateOf(0)
        private set

    /** The window is dimmed now, so a touch that starts now only wakes. */
    var dimmed = false

    /** Something on the screen has to stay readable without a touch: a running countdown. */
    var counting by mutableStateOf(false)

    /** A touch, or anything else that should be seen: the brightness comes back and the wait starts again. */
    val touched: () -> Unit = { touches++ }
}

internal val LocalAwake = staticCompositionLocalOf { Awake() }

/**
 * Tells [StayAwake] of a touch in a window of its own above the game, a dialog's or a menu's, and there too lets the
 * touch that wakes do nothing else.
 */
fun Modifier.wakesOnTouch(): Modifier = composed {
    val awake = LocalAwake.current
    // Beside a dialog the content sees no touch, and the window would close the dialog.
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(window, awake) {
        window?.decorView?.setOnTouchListener(WakingBeside(awake))
        onDispose { window?.decorView?.setOnTouchListener(null) }
    }
    onTouch(awake)
}

/** Takes the gesture that wakes, where no content of the window has it. */
private class WakingBeside(private val awake: Awake) : View.OnTouchListener {
    private var waking = false

    @SuppressLint("ClickableViewAccessibility") // It clicks nothing.
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            waking = awake.dimmed
            if (waking) awake.touched()
        }
        return waking
    }
}

/**
 * Sees every touch before the content does. It takes only the gesture that starts on a dimmed window, all of it: from
 * the first finger down until the last is up.
 */
private fun Modifier.onTouch(awake: Awake): Modifier = pointerInput(awake) {
    awaitPointerEventScope {
        var waking = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            // No finger was down before: a new gesture, judged before this touch restores the brightness.
            if (event.changes.none { it.previousPressed }) {
                waking = event.type == PointerEventType.Press && awake.dimmed
            }
            if (waking) event.changes.forEach { it.consume() }
            // A finger that moves has been seen going down and will be seen going up.
            if (event.type != PointerEventType.Move) awake.touched()
        }
    }
}

/**
 * Keeps the screen on while [content] is shown, and dims the window when it has not been touched for [DIM_AFTER].
 * A touch, or the window gaining or losing focus (a dialog, another app and back), restores the brightness; a touch on
 * the dimmed window does nothing else. While a countdown runs it does not dim, and the wait starts when that is over.
 * [dimmed] is how bright it then is, from 0 to 1.
 */
@Composable
fun StayAwake(dimmed: Float = DIMMED, content: @Composable () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    // None in a preview.
    val window = LocalActivity.current?.window
    val windowInfo = LocalWindowInfo.current
    val awake = remember { Awake() }

    DisposableEffect(view, window) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            window?.brightness = BRIGHTNESS_OVERRIDE_NONE
        }
    }
    LaunchedEffect(window, windowInfo, dimmed) {
        snapshotFlow { Triple(awake.touches, windowInfo.isWindowFocused, awake.counting) }.collectLatest {
            window?.brightness = BRIGHTNESS_OVERRIDE_NONE
            awake.dimmed = false
            if (awake.counting) return@collectLatest
            delay(DIM_AFTER)
            // Never brighter than the user has the screen. The setting runs from 1 to 255; unread, it counts as lowest.
            val users = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 1)
            window?.brightness = min(dimmed, ((users - 1) / 254f).coerceAtLeast(0f))
            awake.dimmed = window != null
        }
    }

    CompositionLocalProvider(LocalAwake provides awake) {
        Box(Modifier.fillMaxSize().onTouch(awake)) { content() }
    }
}

private var Window.brightness: Float
    get() = attributes.screenBrightness
    set(value) {
        attributes = attributes.apply { screenBrightness = value }
    }
