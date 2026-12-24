package orrery.app.ui.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.grouped
import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.AGENDAS_PER_ROUND
import orrery.game.agenda.Choice
import orrery.game.agenda.Resolution
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendaNumbers
import orrery.game.agenda.agendasDone
import orrery.game.agenda.agendasThisRound
import orrery.game.agenda.openAgenda
import orrery.game.agenda.openSecondVote
import orrery.game.agenda.secondVote
import orrery.game.agenda.word
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.nextRound
import orrery.game.setup.seat

private val Outcomes = listOf(AgendaOutcome.ForAgainst, AgendaOutcome.ElectPlayer, AgendaOutcome.ElectPlanet)

/**
 * While something is typed there is no dock, as what the keyboard leaves is for the field and what it finds. What is
 * entered is for one agenda: the caller keys this by how many the round has had.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BetweenAgendas(state: GameState, onAct: (Command) -> Unit, busy: Boolean) {
    val resolved = state.agendasThisRound()
    val done = state.agendasDone()
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(AgendaType.Directive) }
    var kind by rememberSaveable { mutableStateOf(AgendaOutcome.ForAgainst) }
    // The form of an agenda that has no card, and one more agenda than a round has.
    var unlisted by rememberSaveable { mutableStateOf(false) }
    var another by rememberSaveable { mutableStateOf(false) }
    BackHandler(unlisted || another) { if (unlisted) unlisted = false else another = false }

    val again = state.secondVote()
    val over = done >= AGENDAS_PER_ROUND && again == null
    // Read here, so that the act says what was on the screen.
    val typedName = name.trim()
    val typedType = type
    val typedKind = kind
    val startText = "Start round ${state.round.number + 1}"
    val start = { onAct { nextRound() } }

    if (unlisted) {
        ActionPane(
            dock = {
                Acts(null) {
                    PrimaryButton(
                        "Open agenda",
                        { onAct { openAgenda(typedName, typedType, typedKind) } },
                        Modifier.fillMaxWidth(),
                    )
                }
            },
            busy = busy,
            head = { Closable(typedName.ifEmpty { "Agenda not listed" }) { unlisted = false } },
        ) {
            Section("Card type") {
                Segments(
                    listOf(AgendaType.Law, AgendaType.Directive),
                    type,
                    { it.name },
                    { type = it },
                    Modifier.fillMaxWidth(),
                )
            }
            Section("Vote on") { Segments(Outcomes, kind, ::outcomeLabel, { kind = it }, Modifier.fillMaxWidth()) }
        }
        return
    }

    // What is decided is read; nothing is looked for, as nothing can be opened.
    val readOnly = LocalReadOnly.current
    val typing = WindowInsets.isImeVisible
    val keyboard = LocalSoftwareKeyboardController.current
    val found = if (typedName.isEmpty()) emptyList() else state.agendaCards(typedName)
    val named = { card: Agenda -> card.name.equals(typedName, ignoreCase = true) }
    // A card named in full goes first, however many others hold its name.
    val offered = found.sortedByDescending(named).take(MOST_OFFERED)
    // The card that is meant for certain: the one named in full, or the only one found.
    val meant = offered.firstOrNull()?.takeIf { named(it) || found.size == 1 }
    val searching = !over || another
    val brass: Pair<String, () -> Unit>? = when {
        typing -> null
        again != null -> Pair("Vote again on ${again.name}") { onAct { openSecondVote() } }
        !searching -> Pair(startText, start)
        meant != null -> Pair("Open ${meant.name}") { onAct { openAgenda(meant) } }
        else -> null
    }
    val numbers = state.agendaNumbers()
    // The newest first: it is what the table has just decided.
    val cards = resolved.zip(numbers).asReversed()
    ActionPane(
        dock = if (brass != null) {
            { Acts(null) { PrimaryButton(brass.first, brass.second, Modifier.fillMaxWidth()) } }
        } else {
            null
        },
        hint = "Find the agenda that was read out".takeIf { brass == null && !typing },
        busy = busy,
        head = if (another) {
            { Closable("Another agenda") { another = false } }
        } else {
            null
        },
    ) {
        if (!another) {
            val heading = when {
                over -> "Agendas done"

                // A second vote is part of the agenda that called for it.
                (if (again == null) done + 1 else done) <= 1 -> "First agenda"

                else -> "Second agenda"
            }
            Text(heading, style = MaterialTheme.typography.headlineLarge)
        }
        (if (searching) cards.take(1) else cards).forEach { (resolution, number) ->
            // What is typed needs the height more.
            DecidedCard(state, resolution, number, told = resolution === cards.first().first && !typing)
        }
        if (searching) {
            if (!readOnly) {
                Section(null) {
                    Padded { SearchField("Card or name", name) { name = it } }
                    offered.forEach { card ->
                        ListRow(card.name, { onAct { openAgenda(card) } }, trailing = { Chevron() })
                    }
                    ListRow(
                        "Agenda not listed",
                        {
                            keyboard?.hide()
                            unlisted = true
                        },
                        support = typedName.takeIf { it.isNotEmpty() }?.let { "Open “$it” without a card" },
                        trailing = { Chevron() },
                    )
                }
            }
            if (cards.size > 1) {
                Section("Decided this round") {
                    cards.drop(1).forEach { (resolution, number) -> DecidedRow(state, resolution, number) }
                }
            }
        } else if (!readOnly) {
            Section(null) { ListRow("Another agenda", { another = true }, trailing = { Chevron() }) }
        }
        // Under what is typed a slip would end the phase.
        if (!over && !typing && !readOnly) {
            Section("Leave early") {
                ListRow(startText, start, trailing = { Chevron() })
            }
        }
    }
}

/** The heading of what system back closes, with a cross that does the same. */
@Composable
private fun Closable(title: String, onClose: () -> Unit) =
    Row(Modifier.fillMaxWidth().grouped(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
        IconAction(OrreryIcons.Close, "Close", onClose)
    }

/** With [told] what the card does, too, which is when the table has to carry it out. */
@Composable
private fun DecidedCard(state: GameState, resolution: Resolution, number: Int, told: Boolean) = Section(null) {
    Padded {
        Text(title(resolution.name, number), style = MaterialTheme.typography.titleMedium)
        Marked(
            state,
            (resolution.outcome as? Choice.Player)?.seat,
            state.decided(resolution.outcome),
            MaterialTheme.typography.titleLarge,
        )
        if (told) Summary(state, resolution.agenda)
    }
}

@Composable
private fun DecidedRow(state: GameState, resolution: Resolution, number: Int) {
    val seat = (resolution.outcome as? Choice.Player)?.let { state.seat(it.seat) }
    ListRow(
        title(resolution.name, number),
        onClick = null,
        support = state.decided(resolution.outcome),
        leading = seat?.let { { SeatGlyph(it.color) } },
    )
}

private fun GameState.decided(outcome: Choice) = when (outcome) {
    Choice.For, Choice.Against -> "${word(outcome)} wins"
    is Choice.Player, is Choice.Named -> "${word(outcome)} elected"
}

private fun outcomeLabel(kind: AgendaOutcome) = when (kind) {
    AgendaOutcome.ForAgainst -> "For/Against"
    AgendaOutcome.ElectPlayer -> "A player"
    else -> "A planet or name"
}
