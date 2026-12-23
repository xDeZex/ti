package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.agenda.removeLaw
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun LawsScreen(state: GameState, onAct: (Command) -> Unit) = ScrollingPane {
    val type = MaterialTheme.typography
    Text("Laws", style = type.headlineLarge)
    val laws = state.laws()
    if (laws.isEmpty()) Text("No laws are in play.", style = type.bodyLarge)
    val cards = state.setup.ruleset.agendas()
    laws.forEach { law ->
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Text(law.name, style = type.titleLarge)
                Marked(state, (law.elected as? Choice.Player)?.seat, state.word(law.elected), type.headlineSmall)
                cards.firstOrNull { it.id == law.card }?.let { Text(it.summary, style = type.bodyMedium) }
                Text("Passed in round ${law.round}", style = type.bodyMedium)
                QuietButton(
                    "Remove",
                    { onAct { removeLaw(law.id) } },
                    Modifier.semantics { contentDescription = "Remove ${law.name}" },
                )
            }
        }
    }
}
