package orrery.app.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.withContext

/** How long everything takes that moves when the turn, the picker, the voter or the phase does. */
internal const val HANDOVER_MILLIS = 200

private val Slide = 32.dp

/** What was shown until now and what is shown next; the same once the handover is over. */
class Handover<T> internal constructor(
    private val from: T,
    private val to: T,
    private val progress: Animatable<Float, AnimationVector1D>,
) {
    /** Whether a tap would still be meant for the one before. */
    val moving: Boolean get() = from != to

    /** [content] for the new one slides in as the old one fades. Only the new one is there for TalkBack and tests. */
    @Composable
    fun content(content: @Composable (T) -> Unit) {
        Box {
            Box(
                Modifier.graphicsLayer {
                    alpha = if (moving) progress.value else 1f
                    translationX = if (moving) (1 - progress.value) * Slide.toPx() else 0f
                },
            ) { content(to) }
            if (moving) {
                Box(
                    Modifier
                        .clearAndSetSemantics {}
                        // Takes no room, so that what stands below keeps to the new one.
                        .layout { measurable, constraints ->
                            val leaving = measurable.measure(constraints)
                            layout(0, 0) { leaving.place(0, 0) }
                        }
                        .graphicsLayer {
                            alpha = 1 - progress.value
                            translationX = -progress.value * Slide.toPx()
                        },
                ) { content(from) }
            }
        }
    }
}

/**
 * Follows [key] from one value to the next. It is [Handover.moving] from the very composition that brings a new key, so
 * no tap slips in before an effect has run. The first key does not move, and with the system's animations off a change
 * is over in the next frame, unless [motion] says otherwise.
 */
@Composable
fun <T> rememberHandover(key: T, motion: MotionDurationScale? = null): Handover<T> {
    var settled by remember { mutableStateOf(key) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(key) {
        if (key != settled) {
            progress.snapTo(0f)
            withContext(motion ?: EmptyCoroutineContext) { progress.animateTo(1f, tween(HANDOVER_MILLIS)) }
            settled = key
        }
        // For the next one: it must not begin where this one ended.
        progress.snapTo(0f)
    }
    return Handover(settled, key, progress)
}

/** The tick in the hand that a turn, a pick or a vote was taken. It makes no sound. */
@Composable
fun rememberTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { { haptics.performHapticFeedback(HapticFeedbackType.ContextClick) } }
}
