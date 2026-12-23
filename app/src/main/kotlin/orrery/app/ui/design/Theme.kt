package orrery.app.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0E1116)
private val InkRaised = Color(0xFF1A2029)
private val InkText = Color(0xFFF1EDE4)
private val InkBrass = Color(0xFFD9A441)

private val Paper = Color(0xFFF4F0E6)
private val PaperRaised = Color(0xFFFFFFFF)
private val PaperText = Color(0xFF14181F)
private val PaperBrass = Color(0xFF8A5E00)

// `primary` is brass and belongs to the primary action and the active seat only.
private val Night = darkColorScheme(
    primary = InkBrass,
    onPrimary = Ink,
    background = Ink,
    onBackground = InkText,
    surface = Ink,
    onSurface = InkText,
    surfaceContainer = InkRaised,
    outline = InkText.copy(alpha = 0.6f),
)

private val Day = lightColorScheme(
    primary = PaperBrass,
    onPrimary = PaperRaised,
    background = Paper,
    onBackground = PaperText,
    surface = Paper,
    onSurface = PaperText,
    surfaceContainer = PaperRaised,
    outline = PaperText.copy(alpha = 0.6f),
)

/** Night unless asked otherwise: the table decides, not the system setting. */
@Composable
fun OrreryTheme(day: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (day) Day else Night, content = content)
}
