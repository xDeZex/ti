package orrery.app.ui.frontier

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.random.Random
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.TwoPanes
import orrery.game.log.Command
import orrery.game.log.GameState

/** What Thunder's Edge adds to the table; without it, the galactic events of Codex IV alone. A roll that is due stands in the dock; [random] is the app's die. */
@Composable
fun FrontierScreen(state: GameState, onAct: (Command) -> Unit, random: Random = Random.Default) {
    if (!state.setup.ruleset.hasExpedition) {
        ScrollingPane {
            GalacticEvents(state)
            Text("This game is played without Thunder's Edge.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    val roll = rollDock(state, onAct, random)
    val players = @Composable {
        Breakthroughs(state, onAct)
        GalacticEvents(state)
    }
    TwoPanes(side = players) {
        ActionPane(roll.dock, roll.hint) { expanded ->
            Expedition(state, onAct)
            Fracture(state, onAct)
            if (!expanded) players()
        }
    }
}
