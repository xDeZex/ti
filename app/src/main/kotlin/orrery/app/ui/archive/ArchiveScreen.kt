package orrery.app.ui.archive

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton

@Composable
fun ArchiveScreen(onBack: () -> Unit) = Page {
    QuietButton("Back", onBack)
    Text("Archive", style = MaterialTheme.typography.displaySmall)
    Text("Finished games and statistics will be here.", style = MaterialTheme.typography.bodyLarge)
}
