package orrery.app.ui.score

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.Objective
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.ObjectiveProgress
import orrery.game.score.hasScored
import orrery.game.score.isCountedFromSheets
import orrery.game.score.objectiveProgress
import orrery.game.score.publicsToTurnUp
import orrery.game.score.reveal
import orrery.game.score.revealedObjectives
import orrery.game.score.scoredSecretThisRound
import orrery.game.score.scoredSecrets
import orrery.game.score.toggleScore
import orrery.game.score.unreveal
import orrery.game.setup.isEliminated
import orrery.game.setup.seat

/**
 * Where the table scores, on Score and inside the status step alike, so that nobody has to leave the step: the public
 * objectives and the secrets, the seats in [order]. [scoringOnly] leaves out what changes which cards are face up, and
 * puts the secrets first: the public ones grow in number every round and would push them out of sight.
 */
@Composable
fun ObjectiveBoard(state: GameState, onAct: (Command) -> Unit, order: List<Seat>, scoringOnly: Boolean = false) {
    val open = rememberBoardOpen()
    BoardSections(state, onAct, order, open, scoringOnly)
    BoardSheets(state, onAct, open)
}

/**
 * What lies open on the board. Whoever shows [BoardSections] holds it and calls [BoardSheets], both from a place that
 * stays when the layout changes, so that a tablet that is turned keeps what was open and typed.
 */
@Stable
internal class BoardOpen(
    secretFor: MutableState<Int?>,
    revealing: MutableState<Int?>,
    editing: MutableState<Boolean>,
) {
    /** The seat whose secrets are open, which the seat's ledger asks for too. */
    var secretFor by secretFor

    /** The number of cards face up when the reveal was asked for, which says which reveal it is. */
    var revealing by revealing

    var editing by editing
}

@Composable
internal fun rememberBoardOpen(): BoardOpen {
    val secretFor = rememberSaveable { mutableStateOf<Int?>(null) }
    val revealing = rememberSaveable { mutableStateOf<Int?>(null) }
    val editing = rememberSaveable { mutableStateOf(false) }
    return remember { BoardOpen(secretFor, revealing, editing) }
}

@Composable
internal fun BoardSections(
    state: GameState,
    onAct: (Command) -> Unit,
    order: List<Seat>,
    open: BoardOpen,
    scoringOnly: Boolean = false,
) {
    val secrets = @Composable { SecretSection(state, order) { open.secretFor = it.id.index } }
    if (scoringOnly) secrets()
    PublicSection(state, onAct, order, open, scoringOnly)
    if (!scoringOnly) secrets()
}

@Composable
internal fun BoardSheets(state: GameState, onAct: (Command) -> Unit, open: BoardOpen) {
    open.secretFor?.let { state.seat(SeatId(it)) }?.let { seat ->
        SecretSheet(state, seat, onAct) { open.secretFor = null }
    }
    open.revealing?.let { faceUp ->
        RevealPicker(
            state,
            onPick = { card ->
                onAct { reveal(card.id, faceUp) }
                open.revealing = null
            },
            onClose = { open.revealing = null },
        )
    }
}

@Composable
private fun PublicSection(
    state: GameState,
    onAct: (Command) -> Unit,
    order: List<Seat>,
    open: BoardOpen,
    scoringOnly: Boolean,
) {
    val cards = state.revealedObjectives()
    // Removing is rare and takes points with it, so its buttons stay off the cards until asked for.
    val readOnly = LocalReadOnly.current
    val editable = !readOnly && !scoringOnly && state.score.revealed.isNotEmpty()
    if (editable && open.editing) BackHandler { open.editing = false }
    Section(
        "Public objectives",
        action = if (editable) {
            (
                {
                    TextAction(if (open.editing) "Done" else "Edit", { open.editing = !open.editing })
                }
                )
        } else {
            null
        },
    ) {
        cards.forEach { card ->
            // A secret a law made public was never turned up, so only the law can take it away.
            val remove = {
                onAct { unreveal(card.id) }
                open.editing = false
            }
            ObjectiveCard(state, card, order, onAct, remove.takeIf { editable && open.editing })
        }
        // The scoring step only makes up for cards that lie on the table already; the next one is its own step.
        val missing = if (scoringOnly) state.publicsToTurnUp() else 0
        if (!readOnly && (!scoringOnly || missing > 0)) {
            ListRow(
                "Reveal an objective",
                { open.revealing = state.score.revealed.size },
                support = "$missing face up, not entered yet".takeIf { missing > 0 },
                leading = { Icon(OrreryIcons.Add, contentDescription = null) },
                trailing = { Chevron() },
            )
        } else if (cards.isEmpty()) {
            Padded { Text("None entered yet", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun ObjectiveCard(
    state: GameState,
    objective: Objective,
    order: List<Seat>,
    onAct: (Command) -> Unit,
    onRemove: (() -> Unit)?,
) = Padded {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text("${objective.name} · ${objective.vp} VP", style = MaterialTheme.typography.titleMedium)
            Text(objective.condition, style = MaterialTheme.typography.bodyMedium)
            if (!objective.check.isCountedFromSheets()) {
                Text("Confirm at the table", style = MaterialTheme.typography.labelLarge)
            }
        }
        val scored = order.map { it.id }.filter { state.hasScored(it, objective.id) }.toSet()
        SeatChips(
            order,
            onChoose = unlessReadOnly { seat: Seat ->
                val had = seat.id in scored
                onAct { toggleScore(seat.id, objective.id, had) }
            },
            chosen = scored,
            // An eliminated seat can only take back what it has scored.
            enabled = { it.id in scored || !state.isEliminated(it.id) },
            hint = { seat ->
                when {
                    state.isEliminated(seat.id) -> "eliminated"
                    seat.id in scored -> null
                    else -> state.objectiveProgress(seat.id, objective.check)?.hint()
                }
            },
            description = { "${it.name}: ${objective.name}" },
        )
        if (objective.id !in state.score.revealed) {
            Text("Public while its law is in play", style = MaterialTheme.typography.bodyMedium)
        } else if (onRemove != null) {
            TextAction("Remove", onRemove, Modifier.semantics { contentDescription = "Remove ${objective.name}" })
        }
    }
}

/** A secret is read out only when it is scored, so the seat is asked first and the card second. */
@Composable
private fun SecretSection(state: GameState, order: List<Seat>, onChoose: (Seat) -> Unit) {
    // Where the game is only looked at, a tap leads to what a seat has scored, and nowhere for one with nothing.
    val readOnly = LocalReadOnly.current
    Section("Secret objectives") {
        Padded {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val title = if (readOnly) "Scored this round" else "Who scores a secret?"
                Text(title, style = MaterialTheme.typography.titleMedium)
                SeatChips(
                    order,
                    onChoose = onChoose,
                    chosen = order.map { it.id }.filter { state.scoredSecretThisRound(it) }.toSet(),
                    enabled = { !(readOnly || state.isEliminated(it.id)) || state.scoredSecrets(it.id).isNotEmpty() },
                    hint = { seat -> "eliminated".takeIf { state.isEliminated(seat.id) } },
                    description = { "${it.name}: secret objective" },
                )
            }
        }
    }
}

/** "3/4", "2+/4" where there may be more than the sheet shows, or "confirm". */
private fun ObjectiveProgress.hint(): String = when (this) {
    is ObjectiveProgress.Counted -> "$have${if (atLeast) "+" else ""}/$need"
    ObjectiveProgress.Confirm -> "confirm"
}
