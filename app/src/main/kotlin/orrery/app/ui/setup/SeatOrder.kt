package orrery.app.ui.setup

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import orrery.app.ui.design.touchTarget

/** A row being dragged to another place in the table order. */
internal class SeatDrag {
    private var from by mutableIntStateOf(NONE)
    private var offset by mutableFloatStateOf(0f)
    private val heights = mutableStateMapOf<Int, Int>()

    /** For the row at [place]: it is measured, and follows the finger while it is the one dragged. */
    fun row(place: Int): Modifier = Modifier
        .onSizeChanged { heights[place] = it.height }
        .zIndex(if (from == place) 1f else 0f)
        .graphicsLayer { translationY = if (from == place) offset else 0f }

    fun start(place: Int) {
        from = place
        offset = 0f
    }

    fun by(pixels: Float) {
        offset += pixels
    }

    fun cancel() {
        from = NONE
    }

    /** Where the row lands among [rows]: past every neighbour it covers more than half of. */
    fun drop(rows: Int): Int {
        val down = offset > 0
        var left = if (down) offset else -offset
        var place = from
        while (true) {
            val next = if (down) place + 1 else place - 1
            val height = heights[next] ?: break
            if (next !in 0 until rows || left <= height / 2f) break
            left -= height
            place = next
        }
        from = NONE
        return place
    }

    private companion object {
        const val NONE = -1
    }
}

/** Up, down and a handle to drag: how the row at [place] of [rows] changes its place. */
@Composable
internal fun MoveControls(place: Int, rows: Int, drag: SeatDrag, onMove: (from: Int, to: Int) -> Unit) {
    val number = place + 1
    val move by rememberUpdatedState(onMove)
    val count by rememberUpdatedState(rows)
    Step("↑", "Move player $number up", place > 0) { onMove(place, place - 1) }
    Step("↓", "Move player $number down", place < rows - 1) { onMove(place, place + 1) }
    val gesture = remember(place, drag) {
        Modifier.pointerInput(place, drag) {
            detectVerticalDragGestures(
                onDragStart = { drag.start(place) },
                onDragEnd = { move(place, drag.drop(count)) },
                onDragCancel = drag::cancel,
            ) { change, amount ->
                change.consume()
                drag.by(amount)
            }
        }
    }
    Surface(
        gesture.size(touchTarget()).semantics { contentDescription = "Drag player $number" },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { Text("≡", style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun Step(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier.size(touchTarget()).semantics { contentDescription = description },
        enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}
