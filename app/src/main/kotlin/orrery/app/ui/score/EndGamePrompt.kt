package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.LevelSeat
import orrery.game.score.WinnerChoices
import orrery.game.score.contender
import orrery.game.score.contenderOnReopening
import orrery.game.score.endGame
import orrery.game.score.isOver
import orrery.game.score.levelAtEnd
import orrery.game.score.points
import orrery.game.score.winnerChoices
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/**
 * Asks to end the game once a seat would win it. "Keep playing" holds until another seat would, or none; meanwhile the
 * score has the way to end it. Taking an end back counts as "Keep playing".
 */
@Composable
fun EndGamePrompt(state: GameState, onAct: (Command) -> Unit) {
    val contender = state.contender()
    var declined by rememberSaveable { mutableStateOf<Int?>(null) }
    val over = state.isOver()
    val onReopening = if (over) state.contenderOnReopening() else null
    LaunchedEffect(over, onReopening) { if (over) declined = onReopening?.index }
    LaunchedEffect(contender) { if (!over && contender?.index != declined) declined = null }
    if (contender == null || contender.index == declined) return
    val level = state.levelAtEnd()
    val choices = state.winnerChoices()
    val keepPlaying = { declined = contender.index }
    val seat = state.seat(contender) ?: return
    AlertDialog(
        onDismissRequest = keepPlaying,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SeatGlyph(seat.color, Modifier.size(28.dp))
                Text("${seat.name} has ${state.points(contender)}. End the game?")
            }
        },
        text = if (level.size > 1) ({ Level(state, level, choices, onAct) }) else null,
        confirmButton = { PrimaryButton("End game", { onAct { endGame(contender, choices) } }) },
        dismissButton = { SecondaryButton("Keep playing", keepPlaying) },
        // Material's own ground is the tone of the button beside the brass one.
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
}

/** What broke the tie, and a way to name another of the [level] seats: the table may not keep the sheets it is read from. */
@Composable
private fun Level(state: GameState, level: List<LevelSeat>, choices: WinnerChoices, onAct: (Command) -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text("Level on points. Tie break: ${level.joinToString { "${state.nameOf(it.seat)} ${it.tieBreak}" }}.")
    Section(null) {
        level.drop(1).mapNotNull { state.seat(it.seat) }.forEach { other ->
            ListRow(
                "${other.name} wins instead",
                { onAct { endGame(other.id, choices) } },
                leading = { SeatGlyph(other.color) },
            )
        }
    }
}
