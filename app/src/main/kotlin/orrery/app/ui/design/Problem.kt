package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** What went wrong, in words the players can act on. */
@Composable
fun Problem(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)

/** As [Problem], with the [remedy] that a tap brings under it, if there is one. */
@Composable
fun Problem(text: String, modifier: Modifier, remedy: Remedy?) {
    if (remedy == null) return Problem(text, modifier)
    Column(modifier.grouped(), Arrangement.spacedBy(8.dp)) {
        Problem(text)
        SecondaryButton(remedy.name, remedy.act)
    }
}

/** What can be done about a problem on the spot. */
class Remedy(val name: String, val act: () -> Unit)
