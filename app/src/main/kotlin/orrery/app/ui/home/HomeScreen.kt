package orrery.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.game.GameId
import orrery.game.score.standings

/** [newVersion] is the version on offer, if any. */
@Composable
fun HomeScreen(
    appName: String,
    versionName: String,
    games: List<GameEntry>,
    newVersion: String?,
    onNewGame: () -> Unit,
    onOpen: (GameId) -> Unit,
    onArchive: () -> Unit,
    onGalaxy: () -> Unit,
    onCombat: () -> Unit,
    onReference: () -> Unit,
    onAbout: () -> Unit,
) {
    val heading = @Composable {
        Text(appName, style = MaterialTheme.typography.displayMedium)
        Text("Version $versionName", style = MaterialTheme.typography.bodyLarge)
        PrimaryButton("New game", onNewGame)
        if (newVersion != null) QuietButton("Update available: $newVersion", onAbout)
    }
    val links = @Composable {
        QuietButton("Archive", onArchive)
        QuietButton("Galaxy", onGalaxy)
        QuietButton("Combat odds", onCombat)
        QuietButton("Reference", onReference)
        QuietButton("About", onAbout)
    }
    Page { expanded ->
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                    heading()
                    links()
                }
                Games(games, onOpen, Modifier.weight(1f))
            }
        } else {
            heading()
            Games(games, onOpen)
            links()
        }
    }
}

@Composable
private fun Games(games: List<GameEntry>, onOpen: (GameId) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        games.forEach { entry ->
            Surface(
                onClick = { onOpen(entry.id) },
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    val standings = entry.game.standings()
                    Text(
                        if (standings.isEmpty()) "Unreadable game" else "Round ${entry.game.round.number}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        standings.joinToString(", ") { "${it.seat.name} ${it.points}" },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}
