package orrery.app.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

/** How far what is composed here is turned, for a window it opens: that starts unturned on the screen. */
private val LocalQuarterTurns = compositionLocalOf { 0 }

/**
 * [content] turned clockwise by [quarterTurns], for a player on another side of a flat screen.
 * An odd turn measures it with width and height swapped, so it takes the room it shows in; touch turns with it.
 */
@Composable
fun Rotated(quarterTurns: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val turns = quarterTurns.mod(4)
    val sideways = turns % 2 == 1
    val total = (LocalQuarterTurns.current + turns).mod(4)
    val turned = @Composable {
        CompositionLocalProvider(LocalQuarterTurns provides total) {
            Box(propagateMinConstraints = true) { content() }
        }
    }
    Layout(turned, modifier) { measurables, constraints ->
        val child = measurables.single().measure(
            if (sideways) {
                Constraints(constraints.minHeight, constraints.maxHeight, constraints.minWidth, constraints.maxWidth)
            } else {
                constraints
            },
        )
        val width = if (sideways) child.height else child.width
        val height = if (sideways) child.width else child.height
        layout(width, height) {
            child.placeWithLayer((width - child.width) / 2, (height - child.height) / 2) { rotationZ = turns * 90f }
        }
    }
}

/** The [content] of a window of its own, such as a dialog, turned like the place that opened it. */
@Composable
internal fun TurnedAsOpener(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val turns = LocalQuarterTurns.current
    // [Rotated] adds to what it inherits, and this window has not been turned yet.
    CompositionLocalProvider(LocalQuarterTurns provides 0) { Rotated(turns, modifier, content) }
}
