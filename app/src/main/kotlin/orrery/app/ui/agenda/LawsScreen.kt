package orrery.app.ui.agenda

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.Section
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.agenda.Resolution
import orrery.game.agenda.laws
import orrery.game.agenda.passedIn
import orrery.game.agenda.pointsLeaving
import orrery.game.agenda.removeLaw
import orrery.game.agenda.voteOn
import orrery.game.agenda.votesOnDirectives
import orrery.game.agenda.votesOnLawsGone
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState

@Composable
fun LawsScreen(state: GameState, onAct: (Command) -> Unit) = ScrollingPane {
    val type = MaterialTheme.typography
    val laws = state.laws()
    if (laws.isEmpty()) Text("No laws are in play.", style = type.bodyLarge)
    val cards = state.setup.ruleset.agendas()
    var correcting by rememberSaveable { mutableStateOf<Int?>(null) }
    // One group, so it needs no title: the bar above says "Laws".
    if (laws.isNotEmpty()) {
        Section(null, Modifier.widthIn(max = 640.dp)) {
            laws.forEach { law ->
                Padded {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(law.name, Modifier.weight(1f), style = type.titleLarge)
                        val correct = state.voteOn(law)?.let {
                            MenuAct("Correct the vote") { correcting = state.numberOf(it) }
                        }
                        val remove = MenuAct(state.removeText(law.id)) { onAct { removeLaw(law.id) } }
                        RowMenu(law.name, listOfNotNull(correct, remove))
                    }
                    Marked(state, (law.elected as? Choice.Player)?.seat, state.word(law.elected), type.headlineSmall)
                    cards.firstOrNull { it.id == law.card }?.let { Text(it.summary, style = type.bodyMedium) }
                    Text("Passed in round ${state.passedIn(law)}", style = type.bodyMedium)
                }
            }
        }
    }
    val gone = state.votesOnLawsGone()
    val directives = state.votesOnDirectives()
    Votes("Not in play", gone) { correcting = state.numberOf(it) }
    Votes("Directives", directives) { correcting = state.numberOf(it) }
    val vote = (laws.mapNotNull(state::voteOn) + gone + directives).find { state.numberOf(it) == correcting }
    vote?.let { CorrectVote(state, it, onAct) { correcting = null } }
}

/** Rows that lead to the correction of these [votes]; nothing without any. */
@Composable
private fun Votes(title: String, votes: List<Resolution>, onOpen: (Resolution) -> Unit) {
    if (votes.isEmpty()) return
    val readOnly = LocalReadOnly.current
    Section(title, Modifier.widthIn(max = 640.dp)) {
        votes.forEach { vote ->
            ListRow(
                vote.name,
                { onOpen(vote) }.takeUnless { readOnly },
                support = "Voted on in round ${vote.round}",
                trailing = if (readOnly) null else ({ Chevron() }),
            )
        }
    }
}

/** Which of the game's votes [vote] is. */
private fun GameState.numberOf(vote: Resolution): Int = agenda.resolved.indexOf(vote)

private fun GameState.removeText(law: LawId): String {
    val lost = pointsText(pointsLeaving(law).mapValues { -it.value })
    return if (lost.isEmpty()) "Remove" else "Remove: $lost"
}
