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
import orrery.app.GameEntry
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.tappable
import orrery.game.GameId
import orrery.game.log.GameState
import orrery.game.score.standings
import orrery.game.setup.nameOf

/** [newVersion] is the version on offer, if any. [afterCrash] says that this start left a game closed after a crash. */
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
    afterCrash: Boolean = false,
) {
    val heading = @Composable {
        Text(appName, style = MaterialTheme.typography.displayMedium)
        Text("Version $versionName", style = MaterialTheme.typography.bodyLarge)
        if (afterCrash) Problem("Orrery stopped unexpectedly, so it started here. Saved games are not lost.")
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

/** Running games first, then the finished ones; what cannot be read to its end comes last. */
@Composable
private fun Games(games: List<GameEntry>, onOpen: (GameId) -> Unit, modifier: Modifier = Modifier) {
    val (damaged, readable) = games.partition { it.damaged }
    val (finished, running) = readable.partition { it.game?.score?.winner != null }
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Group("Running games", running, onOpen)
        Group("Finished games", finished, onOpen)
        Group("Damaged games", damaged, onOpen)
    }
}

@Composable
private fun Group(title: String, games: List<GameEntry>, onOpen: (GameId) -> Unit) {
    if (games.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleMedium)
    games.forEach { GameCard(it, onOpen) }
}

@Composable
private fun GameCard(entry: GameEntry, onOpen: (GameId) -> Unit) {
    val game = entry.game
    Surface(
        onClick = { onOpen(entry.id) },
        Modifier.fillMaxWidth().tappable(),
        enabled = game != null,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
            Text(entry.title(), style = MaterialTheme.typography.titleLarge)
            if (game != null) {
                Text(
                    game.standings().joinToString(", ") { "${it.seat.name} ${it.points}" },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun GameEntry.title(): String {
    val game = game ?: return "Unreadable game"
    return if (damaged) "Partly unreadable, round ${game.round.number}" else game.title()
}

private fun GameState.title(): String {
    val winner = score.winner ?: return "Round ${round.number}"
    return "Round ${round.number}, ${nameOf(winner)} won"
}
