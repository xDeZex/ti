package orrery.app.ui.agenda

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.Section
import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendasDone
import orrery.game.agenda.onTable
import orrery.game.agenda.revealedAs
import orrery.game.log.GameState

internal const val WHICH_CARD = "Which card was it?"

/** What the table says a hidden card was; a null [card] in it is one the app does not know. */
internal data class Answer(val card: AgendaId?)

/** What a hidden agenda turned out to be, once that is said. [asks] is false for every other agenda. */
internal class TurnedCard(private val asks: Boolean) {
    var answer by mutableStateOf<Answer?>(null)

    val card: AgendaId? get() = answer?.card

    /** [state] with the card turned over; null while the table has not said which it is. */
    fun shown(state: GameState): GameState? =
        if (asks && answer == null) null else card?.let(state::revealedAs) ?: state
}

/** Kept while the same agenda is on the table, also when a vote is changed. */
@Composable
internal fun rememberTurnedCard(state: GameState): TurnedCard {
    val asks = state.agenda.open?.kind == AgendaOutcome.HiddenAgenda && !LocalReadOnly.current
    return remember(state.onTable(), asks) { TurnedCard(asks) }
}

/** The votes are in and the card is turned over: which one it is decides what the outcome does. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TurnCard(state: GameState, open: OpenAgenda, busy: Boolean, onAnswer: (Answer) -> Unit) =
    ActionPane(dock = null, hint = WHICH_CARD.takeUnless { WindowInsets.isImeVisible }, busy = busy) {
        Text(title(open.name, state.agendasDone() + 1), style = MaterialTheme.typography.headlineLarge)
        Section(WHICH_CARD) { CardSearch(state, onAnswer) }
    }

/** Rows of a group: the cards found by name, and the way on without one. */
@Composable
internal fun CardSearch(state: GameState, onAnswer: (Answer) -> Unit) {
    var name by remember { mutableStateOf("") }
    Padded { SearchField("Card", name) { name = it } }
    val found = if (name.isBlank()) emptyList() else state.agendaCards(name)
    found.filter { it.outcome != AgendaOutcome.HiddenAgenda }.take(MOST_OFFERED).forEach { card ->
        ListRow(card.name, { onAnswer(Answer(card.id)) }, trailing = { Chevron() })
    }
    ListRow("Card not listed", {
        onAnswer(Answer(null))
    }, support = "Records the outcome alone", trailing = { Chevron() })
}
