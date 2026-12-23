package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.chosenLine
import orrery.app.ui.design.itemLine
import orrery.app.ui.design.touchTarget
import orrery.game.PlayerColor

/** One player colour as its glyph, to be chosen. */
@Composable
internal fun ColorButton(color: PlayerColor, description: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier
            .size(touchTarget())
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainer,
        border = if (selected) chosenLine() else itemLine(),
    ) {
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            SeatGlyph(color, Modifier.size(32.dp))
        }
    }
}
