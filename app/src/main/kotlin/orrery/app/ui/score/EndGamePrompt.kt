package orrery.app.ui.score

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.wakesOnTouch
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.contender
import orrery.game.score.endGame
import orrery.game.score.points
import orrery.game.setup.nameOf

/** Asks to end the game once a seat would win it. "Keep playing" holds until another seat would, or none. */
@Composable
fun EndGamePrompt(state: GameState, onAct: (Command) -> Unit) {
    val contender = state.contender()
    var declined by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(contender) { if (contender?.index != declined) declined = null }
    if (contender == null || contender.index == declined) return
    val keepPlaying = { declined = contender.index }
    AlertDialog(
        onDismissRequest = keepPlaying,
        modifier = Modifier.wakesOnTouch(),
        title = { Text("${state.nameOf(contender)} has ${state.points(contender)}. End the game?") },
        confirmButton = { PrimaryButton("End game", { onAct { endGame(contender) } }) },
        dismissButton = { QuietButton("Keep playing", keepPlaying) },
    )
}
