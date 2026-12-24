package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Section
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.agenda.laws
import orrery.game.agenda.passedIn
import orrery.game.agenda.pointsLeaving
import orrery.game.agenda.removeLaw
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf

@Composable
fun LawsScreen(state: GameState, onAct: (Command) -> Unit) = ScrollingPane {
    val type = MaterialTheme.typography
    val laws = state.laws()
    if (laws.isEmpty()) Text("No laws are in play.", style = type.bodyLarge)
    val cards = state.setup.ruleset.agendas()
    if (laws.isEmpty()) return@ScrollingPane
    // One group, so it needs no title: the bar above says "Laws".
    Section(null, Modifier.widthIn(max = 640.dp)) {
        laws.forEach { law ->
            Padded {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(law.name, Modifier.weight(1f), style = type.titleLarge)
                    RowMenu(law.name, listOf(MenuAct(state.removeText(law.id)) { onAct { removeLaw(law.id) } }))
                }
                Marked(state, (law.elected as? Choice.Player)?.seat, state.word(law.elected), type.headlineSmall)
                cards.firstOrNull { it.id == law.card }?.let { Text(it.summary, style = type.bodyMedium) }
                Text("Passed in round ${state.passedIn(law)}", style = type.bodyMedium)
            }
        }
    }
}

private fun GameState.removeText(law: LawId): String {
    val lost = pointsLeaving(law).entries.joinToString { (seat, points) -> "${nameOf(seat)} loses $points VP" }
    return if (lost.isEmpty()) "Remove" else "Remove: $lost"
}
