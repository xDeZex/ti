package orrery.app.ui.score

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.Stepper
import orrery.catalog.VpSourceEntry
import orrery.catalog.VpValue
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.Grant
import orrery.game.score.addPoints
import orrery.game.score.addableSources
import orrery.game.score.isMovable
import orrery.game.score.ledger
import orrery.game.score.losePoint
import orrery.game.score.points
import orrery.game.score.scoredSecrets
import orrery.game.score.secretCount
import orrery.game.score.secretObjectives
import orrery.game.score.setSecretCount
import orrery.game.score.sourceName
import orrery.game.score.toggleScore
import orrery.game.score.transferPoint
import orrery.game.setup.isEliminated
import orrery.game.setup.seatsPlaying

/** Above the cap on purpose: going past it is advice, not a wall. */
private const val MOST_SECRETS = 9

/** Where one seat's points came from, its secrets, and the other ways to a point. */
@Composable
internal fun SeatLedger(state: GameState, seat: Seat, onAct: (Command) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    ScrollingPane {
        QuietButton("Back", onClose)
        val out = state.isEliminated(seat.id)
        Heading(seat, state.points(seat.id), out)
        state.ledger(seat.id).forEach { LedgerLine(state, it, onAct) }
        Secrets(state, seat, out, onAct)
        if (!out) AddPoints(state, seat, onAct)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Heading(seat: Seat, points: Int, out: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(seat.color, Modifier.size(28.dp))
        Text(seat.name, style = MaterialTheme.typography.headlineLarge)
        Text("$points VP", style = MaterialTheme.typography.headlineLarge)
        if (out) Text("Eliminated", style = MaterialTheme.typography.titleLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerLine(state: GameState, grant: Grant, onAct: (Command) -> Unit) {
    val source = state.sourceName(grant.source)
    Text("Round ${grant.round} · $source · ${signed(grant.points)}", style = MaterialTheme.typography.titleMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val loss = lossText(grant.points)
        QuietButton(
            loss,
            { onAct { losePoint(grant.id) } },
            Modifier.semantics { contentDescription = "$loss: $source" },
        )
        if (state.isMovable(grant)) {
            Text("Move to", style = MaterialTheme.typography.bodyLarge)
            state.seatsPlaying().filter { it.id != grant.seat }.forEach { other ->
                SeatButton(
                    other,
                    other.name,
                    { onAct { transferPoint(grant.id, other.id) } },
                    Modifier.semantics { contentDescription = "Move $source to ${other.name}" },
                )
            }
        }
    }
}

@Composable
private fun Secrets(state: GameState, seat: Seat, out: Boolean, onAct: (Command) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val scored = state.scoredSecrets(seat.id)
    if (!out) {
        Stepper(
            "${seat.name}: secrets held or scored",
            state.secretCount(seat.id),
            { onAct { setSecretCount(seat.id, it) } },
            scored.size..MOST_SECRETS,
        )
    }
    if (scored.isNotEmpty()) {
        Text("Scored: ${scored.joinToString { it.name }}", style = MaterialTheme.typography.bodyLarge)
    }
    if (out) return
    QuietButton("Score a secret", { choosing = true })
    if (choosing) {
        Sheet("${seat.name}'s secrets", { choosing = false }, glyph = { SeatGlyph(seat.color) }) {
            CardRows("Search secrets", state.secretObjectives() - scored.toSet(), { it.name }) { card ->
                onAct { toggleScore(seat.id, card.id) }
                choosing = false
            }
        }
    }
}

@Composable
private fun AddPoints(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    Text("Add points", style = MaterialTheme.typography.titleLarge)
    state.addableSources().forEach { source ->
        AddableSource(source) { sign -> onAct { addPoints(seat.id, source.id, sign) } }
    }
}

/** A source worth a set number is one button; one that depends on the game is given or taken one at a time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddableSource(source: VpSourceEntry, onAdd: (sign: Int) -> Unit) {
    when (val vp = source.vp) {
        is VpValue.Fixed -> QuietButton("${source.name} · ${signed(vp.points)}", { onAdd(1) })

        is VpValue.Varies -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(source.name, style = MaterialTheme.typography.titleMedium)
            QuietButton("+1", { onAdd(1) }, Modifier.semantics { contentDescription = "${source.name} +1" })
            QuietButton("−1", { onAdd(-1) }, Modifier.semantics { contentDescription = "${source.name} −1" })
        }
    }
}

/** What taking a ledger line away does to the seat's score. */
private fun lossText(points: Int) = when {
    points < 0 -> "Remove penalty"
    points == 1 -> "Lose point"
    else -> "Lose $points points"
}

private fun signed(points: Int) = if (points < 0) "−${-points}" else "+$points"
