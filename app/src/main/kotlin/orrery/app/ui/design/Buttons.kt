package orrery.app.ui.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The touch target a tablet needs; a phone may have it too. */
private val MinHeight = 64.dp

/** The one thing to do next. [style] is for a button that is read from further away. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
) {
    Button(onClick, modifier.tappable(MinHeight)) {
        Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = style)
    }
}

/** [padding] is less where a word would break. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    padding: PaddingValues = ButtonDefaults.ContentPadding,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick,
        modifier.tappable(MinHeight),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = padding,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
