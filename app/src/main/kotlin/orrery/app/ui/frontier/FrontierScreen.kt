package orrery.app.ui.frontier

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.random.Random
import orrery.app.ui.design.ScrollingPane
import orrery.game.frontier.claimSlice
import orrery.game.frontier.expedition
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.isEliminated
import orrery.game.setup.seatsPlaying

/** What Thunder's Edge adds to the table. A roll that is due stays in sight below it; [random] is the app's die. */
@Composable
fun FrontierScreen(state: GameState, onAct: (Command) -> Unit, random: Random = Random.Default) {
    if (!state.setup.ruleset.hasExpedition) {
        ScrollingPane {
            Text("Expedition", style = MaterialTheme.typography.headlineLarge)
            Text("This game is played without Thunder's Edge.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    Column {
        Box(Modifier.weight(1f)) {
            ScrollingPane {
                Expedition(state, onAct)
                Breakthroughs(state, onAct)
                Fracture(state, onAct)
                GalacticEvents(state)
            }
        }
        FractureDie(state, onAct, random)
    }
}

/** "Claim" on a slice asks who, and a tap on the player claims it. */
@Composable
private fun Expedition(state: GameState, onAct: (Command) -> Unit) {
    val slices = state.expedition()
    // The id of the slice that is asking who claims it.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }

    Text("Expedition", style = MaterialTheme.typography.headlineLarge)
    Text(
        "${slices.count { it.claimant != null }} of ${slices.size} slices claimed. " +
            "One may be claimed at the end of a turn.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Cells(slices) { shown, modifier ->
        val id = shown.slice.id
        SliceCard(
            shown,
            state.seatsPlaying(),
            claimantOut = shown.claimant?.let { state.isEliminated(it.id) } == true,
            asking = asking == id.value,
            onAsk = { asking = if (asking == id.value) null else id.value },
            onClaim = { seat ->
                asking = null
                onAct { claimSlice(seat, id) }
            },
            modifier,
        )
    }
}
