package orrery.app.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import orrery.game.PlayerColor

/** A player's colour on the night or the day ground. Black is the colour of its outline and hatching. */
fun PlayerColor.shade(day: Boolean): Color = when (this) {
    PlayerColor.Red -> if (day) Color(0xFFB3261E) else Color(0xFFFF6B5E)
    PlayerColor.Blue -> if (day) Color(0xFF1457B8) else Color(0xFF5AA9FF)
    PlayerColor.Green -> if (day) Color(0xFF1B6B2F) else Color(0xFF4CC76B)
    PlayerColor.Yellow -> if (day) Color(0xFF756000) else Color(0xFFF5DF4D)
    PlayerColor.Purple -> if (day) Color(0xFF6A32B0) else Color(0xFFB98CFF)
    PlayerColor.Black -> if (day) Color(0xFF3D424B) else Color(0xFFC9CDD4)
    PlayerColor.Orange -> if (day) Color(0xFFA34100) else Color(0xFFFF8A2A)
    PlayerColor.Pink -> if (day) Color(0xFFAD1765) else Color(0xFFFF8CCB)
}

/** [shade] on the theme around the caller. */
@Composable
@ReadOnlyComposable
fun playerColor(color: PlayerColor): Color = color.shade(day = MaterialTheme.colorScheme.background.luminance() > 0.5f)
