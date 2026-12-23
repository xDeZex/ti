package orrery.app.ui.frontier

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import orrery.app.ui.design.Key
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.touchTarget
import orrery.game.SeatId
import orrery.game.frontier.FractureRoll
import orrery.game.frontier.fractureRoller
import orrery.game.frontier.isFractureOpen
import orrery.game.frontier.rollFracture
import orrery.game.frontier.setFractureOpen
import orrery.game.frontier.styxHolder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf

/** Whether the Fracture is in play, with the way to correct it. */
@Composable
internal fun Fracture(state: GameState, onAct: (Command) -> Unit) {
    val open = state.isFractureOpen()
    Text("The Fracture", style = MaterialTheme.typography.headlineMedium)
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open) "In play" else "Not in play",
                Modifier.weight(1f).padding(end = 12.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            QuietButton(if (open) "Close Fracture" else "Open Fracture", { onAct { setFractureOpen(!open) } })
        }
        state.frontier.lastRoll?.let { Text(state.outcome(it), style = MaterialTheme.typography.bodyMedium) }
    }
    if (open || state.styxHolder() != null) Styx(state, onAct)
}

/** The roll someone owes for the Fracture, by the app or typed from a real die, and then what it showed. */
@Composable
internal fun FractureDie(state: GameState, onAct: (Command) -> Unit, random: Random) {
    // The roll just made here, until it is read. An undo takes it off the screen too.
    var made by remember { mutableStateOf<FractureRoll?>(null) }
    val shown = made?.takeIf { it == state.frontier.lastRoll }
    val roller = state.fractureRoller()
    if (roller == null && shown == null) return

    fun roll(seat: SeatId, value: Int) {
        made = FractureRoll(seat, value)
        onAct { rollFracture(seat, value) }
    }
    // The line sets it off from the cards that scroll away under it.
    val line = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface)
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), line) {
        if (shown != null) Text(state.outcome(shown), style = MaterialTheme.typography.titleLarge)
        if (roller == null) {
            QuietButton("OK", { made = null })
        } else {
            // Thrown in the tap: a command may be run more than once.
            RollDue(state, roller, {
                roll(roller, state.setup.ruleset.fractureDie.random(random))
            }, { roll(roller, it) }) {
                onAct { setFractureOpen(false) }
            }
        }
    }
}

@Composable
private fun RollDue(state: GameState, roller: SeatId, onRoll: () -> Unit, onTyped: (Int) -> Unit, onSkip: () -> Unit) {
    val rules = state.setup.ruleset
    var typing by remember(roller) { mutableStateOf(false) }
    Text("${state.nameOf(roller)} rolls for the Fracture", style = MaterialTheme.typography.titleLarge)
    Text("It opens on ${rules.fractureOpensOn.joinToString(" or ")}.", style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (typing) {
            rules.fractureDie.forEach { value ->
                Key("$value", { onTyped(value) }, Modifier.size(touchTarget()), description = "The die shows $value")
            }
            QuietButton("Back", { typing = false })
        } else {
            PrimaryButton("Roll", onRoll)
            QuietButton("Real die", { typing = true })
            QuietButton("No roll", onSkip)
        }
    }
}

private fun GameState.outcome(roll: FractureRoll): String {
    val opened = roll.value in setup.ruleset.fractureOpensOn
    return "${nameOf(roll.seat)} rolled ${roll.value}. The Fracture ${if (opened) "opens" else "stays closed"}."
}
