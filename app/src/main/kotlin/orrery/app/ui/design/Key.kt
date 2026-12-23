package orrery.app.ui.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The smallest a thing to tap may be in this window. */
@Composable
internal fun touchTarget(): Dp = if (LocalExpanded.current) 64.dp else 48.dp

/** A key of a pad or a stepper; [modifier] gives its size. */
@Composable
internal fun Key(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
) {
    OutlinedButton(
        onClick,
        if (description == null) modifier else modifier.semantics { contentDescription = description },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(text, maxLines = 1, style = MaterialTheme.typography.headlineSmall)
    }
}
