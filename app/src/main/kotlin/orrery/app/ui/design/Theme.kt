package orrery.app.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import orrery.app.R

private val Ink = Color(0xFF0E1116)
private val InkGroup = Color(0xFF151B24)
private val InkItem = Color(0xFF202834)
private val InkTonal = Color(0xFF2C3644)
private val InkText = Color(0xFFF1EDE4)
private val InkSelected = Color(0xFF3A4454)
private val InkBrass = Color(0xFFD9A441)

private val Paper = Color(0xFFF4F0E6)
private val PaperGroup = Color(0xFFFBF8F1)
private val PaperItem = Color(0xFFFFFFFF)
private val PaperTonal = Color(0xFFE6DFCF)
private val PaperText = Color(0xFF14181F)
private val PaperSelected = Color(0xFFD8D1C0)
private val PaperBrass = Color(0xFF8A5E00)

// The levels: background, the ground of a group, a thing to tap on it, a tonal button, and what is chosen.
// `secondaryContainer` is what Material's chips turn when chosen: the same as everything chosen, never inverted.
// `primary` is brass and belongs to the primary action and the active seat only.
private val Night = darkColorScheme(
    primary = InkBrass,
    onPrimary = Ink,
    background = Ink,
    onBackground = InkText,
    surface = Ink,
    onSurface = InkText,
    surfaceContainerLow = InkGroup,
    surfaceContainer = InkItem,
    surfaceContainerHigh = InkTonal,
    surfaceContainerHighest = InkSelected,
    secondaryContainer = InkSelected,
    onSecondaryContainer = InkText,
    outline = InkText.copy(alpha = 0.6f),
    outlineVariant = InkText.copy(alpha = 0.35f),
)

private val Day = lightColorScheme(
    primary = PaperBrass,
    onPrimary = PaperItem,
    background = Paper,
    onBackground = PaperText,
    surface = Paper,
    onSurface = PaperText,
    surfaceContainerLow = PaperGroup,
    surfaceContainer = PaperItem,
    surfaceContainerHigh = PaperTonal,
    surfaceContainerHighest = PaperSelected,
    secondaryContainer = PaperSelected,
    onSecondaryContainer = PaperText,
    outline = PaperText.copy(alpha = 0.6f),
    outlineVariant = PaperText.copy(alpha = 0.35f),
)

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

private val BarlowCondensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

/** Names and numerals: tabular figures keep a changing number from moving. */
private fun TextStyle.condensed() =
    copy(fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

private fun TextStyle.text() = copy(fontFamily = Barlow)

private val Type = Typography().run {
    Typography(
        displayLarge = displayLarge.condensed(),
        displayMedium = displayMedium.condensed(),
        displaySmall = displaySmall.condensed(),
        headlineLarge = headlineLarge.condensed(),
        headlineMedium = headlineMedium.condensed(),
        headlineSmall = headlineSmall.condensed(),
        titleLarge = titleLarge.condensed(),
        titleMedium = titleMedium.text(),
        titleSmall = titleSmall.text(),
        bodyLarge = bodyLarge.text(),
        bodyMedium = bodyMedium.text(),
        bodySmall = bodySmall.text(),
        labelLarge = labelLarge.text(),
        labelMedium = labelMedium.text(),
        labelSmall = labelSmall.text(),
    )
}

/** That of the active player's name. Large letters in the brass of the day read worse on paper than the text does. */
@Composable
internal fun activeNameColor(): Color = MaterialTheme.colorScheme.run {
    if (primary == PaperBrass) onSurface else primary
}

/** Night unless asked otherwise: the table decides, not the system setting. */
@Composable
fun OrreryTheme(day: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (day) Day else Night, typography = Type, content = content)
}
