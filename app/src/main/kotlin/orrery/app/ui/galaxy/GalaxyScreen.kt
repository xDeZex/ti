package orrery.app.ui.galaxy

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton

@Composable
fun GalaxyScreen(onBack: () -> Unit) = Page {
    QuietButton("Back", onBack)
    Text("Galaxy", style = MaterialTheme.typography.displaySmall)
    Text("The map and the draft will be here.", style = MaterialTheme.typography.bodyLarge)
}
