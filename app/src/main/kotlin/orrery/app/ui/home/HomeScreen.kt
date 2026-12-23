package orrery.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.QuietButton
import orrery.catalog.StrategyCard

/** [newVersion] is the version on offer, if any. */
@Composable
fun HomeScreen(
    appName: String,
    versionName: String,
    strategyCards: List<StrategyCard>,
    newVersion: String?,
    onAbout: () -> Unit,
) {
    Page { expanded ->
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    Heading(appName, versionName, newVersion, onAbout)
                }
                StrategyCards(strategyCards, Modifier.weight(1f))
            }
        } else {
            Heading(appName, versionName, newVersion, onAbout)
            StrategyCards(strategyCards)
        }
    }
}

@Composable
private fun Heading(appName: String, versionName: String, newVersion: String?, onAbout: () -> Unit) {
    Text(appName, style = MaterialTheme.typography.displayMedium)
    Text("Version $versionName", style = MaterialTheme.typography.bodyLarge)
    if (newVersion != null) QuietButton("Update available: $newVersion", onAbout)
    QuietButton("About", onAbout)
}

@Composable
private fun StrategyCards(cards: List<StrategyCard>, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        cards.forEach { card ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("${card.initiative}", Modifier.width(32.dp), style = MaterialTheme.typography.titleLarge)
                    Text(card.name, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
