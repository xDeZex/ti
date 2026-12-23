package orrery.app.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

/**
 * [content] turned clockwise by [quarterTurns], for a player on another side of a flat screen.
 * An odd turn measures it with width and height swapped, so it takes the room it shows in; touch turns with it.
 */
@Composable
fun Rotated(quarterTurns: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val turns = quarterTurns.mod(4)
    val sideways = turns % 2 == 1
    Layout({ Box(propagateMinConstraints = true) { content() } }, modifier) { measurables, constraints ->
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
