package orrery.app.ui.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/** The smallest a thing to tap may be in this window. */
@Composable
internal fun touchTarget(): Dp = LocalTouchTarget.current

/** At least a [touchTarget] each way, or as high as [height] where that is more. */
@Composable
internal fun Modifier.tappable(height: Dp = 0.dp): Modifier =
    touchTarget().let { sizeIn(minWidth = it, minHeight = max(it, height)) }

/** A key of a pad or a stepper; [modifier] gives its size. */
@Composable
internal fun Key(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
    icon: ImageVector? = null,
) {
    OutlinedButton(
        onClick,
        if (description == null) modifier else modifier.semantics { contentDescription = description },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = Color.Transparent,
        ),
        border = itemLine(),
        contentPadding = PaddingValues(0.dp),
    ) {
        if (icon == null) {
            Text(text, maxLines = 1, style = MaterialTheme.typography.headlineSmall)
        } else {
            Icon(icon, contentDescription = null)
        }
    }
}
