package orrery.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.GameEntry
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.pickingSeat
import orrery.game.score.standings
import orrery.game.setup.seat

/** How many games other than the one to continue are listed here; the archive has them all. */
private const val OTHERS = 3

/** The open game while it is on other devices too, and [how] in words. */
class SharedGame(val id: GameId, val how: String)

/**
 * [games] is null until the files have been read. [newVersion] is the version on offer, if any. [afterCrash] says that
 * this start left a game closed after a crash. The game that is [shared] says so, and that line leads to its devices.
 */
@Composable
fun HomeScreen(
    appName: String,
    versionName: String,
    games: List<GameEntry>?,
    newVersion: String?,
    onNewGame: () -> Unit,
    onOpen: (GameId) -> Unit,
    onJoin: () -> Unit,
    onArchive: () -> Unit,
    onGalaxy: () -> Unit,
    onCombat: () -> Unit,
    onReference: () -> Unit,
    onAbout: () -> Unit,
    afterCrash: Boolean = false,
    shared: SharedGame? = null,
    onDevices: () -> Unit = {},
) {
    val recent = games.orEmpty().sortedByDescending { it.lastPlayed }
    val current = recent.firstOrNull { it.isRunning }
    val others = recent.filter { it !== current }.sortedBy { if (it.id == shared?.id) -1 else it.rank }.take(OTHERS)
    val sharing = @Composable { entry: GameEntry ->
        if (entry.id == shared?.id) Link(shared.how, onDevices)
    }

    val header = @Composable {
        Row(Modifier.fillMaxWidth().grouped(), verticalAlignment = Alignment.CenterVertically) {
            Text(appName, Modifier.weight(1f), style = MaterialTheme.typography.displayMedium)
            TextAction("About", onAbout)
        }
    }
    val start = @Composable {
        if (afterCrash) Problem("Orrery stopped unexpectedly, so it started here. Saved games are not lost.")
        if (current != null) {
            Section(null) {
                Continue(current, onOpen, Modifier.says(shared?.takeIf { it.id == current.id }))
                sharing(current)
            }
        }
        Section(null) {
            Padded {
                if (current == null) {
                    PrimaryButton("New game", onNewGame, Modifier.fillMaxWidth())
                } else {
                    SecondaryButton("New game", onNewGame, Modifier.fillMaxWidth())
                }
            }
            Link("Join a game", onJoin)
        }
    }
    val otherGames = @Composable {
        // Without a game to continue, there is none that these are other than.
        Section(if (current == null || others.isEmpty()) "Saved games" else "Other games") {
            others.forEach { entry ->
                GameRow(entry, onOpen, Modifier.says(shared?.takeIf { it.id == entry.id }))
                sharing(entry)
            }
            Link("All in the archive", onArchive)
        }
    }
    val without = @Composable {
        Section("Without a game") {
            Link("Galaxy and draft", onGalaxy)
            Link("Combat", onCombat)
            Link("Reference", onReference)
        }
    }
    val version = @Composable {
        Section(null) {
            ListRow("Version $versionName", onClick = null)
            if (newVersion != null) Link("Update available: $newVersion", onAbout)
        }
    }
    Page { expanded ->
        header()
        // What would stand here depends on the games; anything shown before them would move under the finger.
        if (games == null) return@Page
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(24.dp)) {
                    start()
                    without()
                }
                // The version and an update stand here, where they are seen without scrolling.
                Column(Modifier.weight(1f), Arrangement.spacedBy(24.dp)) {
                    otherGames()
                    version()
                }
            }
        } else {
            start()
            otherGames()
            without()
            version()
        }
    }
}

@Composable
private fun Link(title: String, onClick: () -> Unit) = ListRow(title, onClick, trailing = { Chevron() })

/** Whoever hears of the game hears how it is shared, which stands in a line of its own below. */
private fun Modifier.says(shared: SharedGame?) =
    if (shared == null) this else semantics { stateDescription = shared.how }

/** The game played last, as it stands, one tap from going on. */
@Composable
private fun Continue(entry: GameEntry, onOpen: (GameId) -> Unit, button: Modifier) {
    val game = entry.game ?: return
    Padded {
        val type = MaterialTheme.typography
        Text("Round ${game.round.number} · ${game.round.phase.name}", style = type.titleLarge)
        game.turn()?.let { (seat, what) -> Marked(seat, what) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            game.standings().forEach { Marked(it.seat, "${it.seat.name} ${it.points}") }
        }
        entry.played?.let { Text(it, style = type.bodyMedium) }
        PrimaryButton("Continue", { onOpen(entry.id) }, button.fillMaxWidth())
    }
}

/** A text about [seat], behind its glyph. */
@Composable
private fun Marked(seat: Seat, text: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(seat.color, Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

/** Whose move it is, where the game waits for one player. */
private fun GameState.turn(): Pair<Seat, String>? = when (round.phase) {
    Phase.Strategy -> pickingSeat()?.let(::seat)?.let { it to "${it.name} picks" }

    Phase.Action -> {
        val action = round.strategicAction
        if (action == null) {
            activeSeat()?.let(::seat)?.let { it to "${it.name}'s turn" }
        } else {
            val card = setup.ruleset.strategyCard(action.card)
            seat(action.seat)?.let { player ->
                card?.let { player to "${player.name} plays ${it.initiative} ${it.name}" }
            }
        }
    }

    else -> null
}

@Composable
private fun GameRow(entry: GameEntry, onOpen: (GameId) -> Unit, modifier: Modifier) {
    val game = entry.game
    ListRow(
        entry.title { name, round -> "$name won, round $round" },
        onClick = if (game == null) null else ({ onOpen(entry.id) }),
        modifier = modifier,
        support = listOfNotNull(entry.standings, entry.played).joinToString("\n").ifEmpty { null },
        leading = entry.winner?.let { { SeatGlyph(it.color) } },
        trailing = if (game == null) null else ({ Chevron() }),
        enabled = game != null,
    )
}

private val GameEntry.isRunning: Boolean get() = !damaged && game != null && game.score.winner == null

/** Running games first, then the finished ones; what cannot be read to its end comes last. */
private val GameEntry.rank: Int
    get() = when {
        damaged -> 2
        isRunning -> 0
        else -> 1
    }
