package orrery.app.ui.frontier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ScrollingPane
import orrery.game.log.Command
import orrery.game.log.GameState

/** What Thunder's Edge adds to the table. A roll that is due stands in the dock; [random] is the app's die. */
@Composable
fun FrontierScreen(state: GameState, onAct: (Command) -> Unit, random: Random = Random.Default) {
    if (!state.setup.ruleset.hasExpedition) {
        ScrollingPane {
            Text("This game is played without Thunder's Edge.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    val roll = rollDock(state, onAct, random)
    ActionPane(roll.dock, roll.hint) { expanded ->
        val board: @Composable ColumnScope.() -> Unit = {
            Expedition(state, onAct)
            Fracture(state, onAct)
        }
        val players: @Composable ColumnScope.() -> Unit = {
            Breakthroughs(state, onAct)
            GalacticEvents(state)
        }
        if (expanded) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(24.dp), content = board)
                Column(Modifier.weight(1f), Arrangement.spacedBy(24.dp), content = players)
            }
        } else {
            board()
            players()
        }
    }
}
