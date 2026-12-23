package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.label
import orrery.app.ui.design.tappable
import orrery.catalog.Objective
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.ObjectiveProgress
import orrery.game.score.deckSpent
import orrery.game.score.endGame
import orrery.game.score.hasScored
import orrery.game.score.isCountedFromSheets
import orrery.game.score.leader
import orrery.game.score.objectiveProgress
import orrery.game.score.reveal
import orrery.game.score.revealedObjectives
import orrery.game.score.toggleScore
import orrery.game.score.unreveal
import orrery.game.score.unrevealed
import orrery.game.setup.isEliminated

/**
 * The public objectives face up and the secrets made public, each with one button per seat: a tap scores it, another
 * takes it back. A seat that keeps its sheet sees on its button how far it is.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PublicObjectives(state: GameState, onAct: (Command) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text("Public objectives", style = MaterialTheme.typography.titleLarge)
        // Removing is rare and takes points with it, so its buttons stay off the scoring grid until asked for.
        if (state.score.revealed.isNotEmpty()) {
            SecondaryButton(if (removing) "Done removing" else "Remove a card") { removing = !removing }
        }
    }
    state.revealedObjectives().forEach { card ->
        ObjectiveCard(state, card, removing, onAct) {
            onAct { unreveal(card.id) }
            removing = false
        }
    }
    if (choosing) {
        CardSearch(
            "Search objectives",
            state.unrevealed(),
            title = { "${it.name} · stage ${it.stage}" },
            onClose = { choosing = false },
        ) {
            onAct { reveal(it.id) }
            choosing = false
        }
    } else {
        QuietButton("Reveal objective", { choosing = true })
    }
    if (state.deckSpent() && state.score.winner == null) {
        QuietButton("No card left to reveal", { onAct { endGame(leader()) } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectiveCard(
    state: GameState,
    objective: Objective,
    removing: Boolean,
    onAct: (Command) -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${objective.name} · ${objective.vp} VP", style = MaterialTheme.typography.titleMedium)
        Text(objective.condition, style = MaterialTheme.typography.bodyMedium)
        if (!objective.check.isCountedFromSheets()) {
            Text("Confirm at the table", style = MaterialTheme.typography.labelLarge)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.setup.seats.forEach { seat ->
                val scored = state.hasScored(seat.id, objective.id)
                val progress = if (scored) null else state.objectiveProgress(seat.id, objective.check)
                val out = state.isEliminated(seat.id)
                val hint = progress?.takeUnless { out }?.hint()
                // An eliminated seat can only take back what it has scored.
                ScoreToggle(state.label(seat), seat, objective, scored, enabled = scored || !out, hint) {
                    onAct { toggleScore(seat.id, objective.id) }
                }
            }
        }
        // A secret a law made public was never turned up, so only the law can take it away.
        if (objective.id !in state.score.revealed) {
            Text("Public while its law is in play", style = MaterialTheme.typography.bodyMedium)
        } else if (removing) {
            SecondaryButton("Remove ${objective.name}", onRemove)
        }
    }
}

/** Plain text, so it does not compete with the buttons that score. */
@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick,
        Modifier.tappable(),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ScoreToggle(
    name: String,
    seat: Seat,
    objective: Objective,
    scored: Boolean,
    enabled: Boolean,
    hint: String?,
    onToggle: () -> Unit,
) {
    FilterChip(
        selected = scored,
        onClick = onToggle,
        enabled = enabled,
        label = {
            Text(listOfNotNull(name, hint).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
        },
        modifier = Modifier
            .tappable(height = 56.dp)
            .semantics { contentDescription = "${seat.name}: ${objective.name}" },
        leadingIcon = { SeatGlyph(seat.color, Modifier.size(20.dp)) },
        trailingIcon = if (scored) ({ Text("✓") }) else null,
    )
}

/** "3/4", "2+/4" where there may be more than the sheet shows, or "confirm". */
private fun ObjectiveProgress.hint(): String = when (this) {
    is ObjectiveProgress.Counted -> "$have${if (atLeast) "+" else ""}/$need"
    ObjectiveProgress.Confirm -> "confirm"
}
