package orrery.app.ui.agenda

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.NumberPad
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SearchField
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.rememberTick
import orrery.app.ui.design.tappable
import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.SeatId
import orrery.game.agenda.AGENDAS_PER_ROUND
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.Vote
import orrery.game.agenda.abstain
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendaNumbers
import orrery.game.agenda.agendasDone
import orrery.game.agenda.agendasThisRound
import orrery.game.agenda.backing
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.choices
import orrery.game.agenda.leading
import orrery.game.agenda.needsPointFor
import orrery.game.agenda.nonVoters
import orrery.game.agenda.openAgenda
import orrery.game.agenda.openSecondVote
import orrery.game.agenda.playRider
import orrery.game.agenda.resolveAgenda
import orrery.game.agenda.secondVote
import orrery.game.agenda.suggestions
import orrery.game.agenda.tally
import orrery.game.agenda.voteBar
import orrery.game.agenda.voter
import orrery.game.agenda.votesFromPlanets
import orrery.game.agenda.votingOrder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.nextRound
import orrery.game.round.speaker
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** A list to choose from that is longer than this waits until something is typed. */
private const val SHORT_LIST = 8

private const val MOST_OFFERED = 6

/** The least a pane needs for a whole ballot to stand below what scrolls, and the most choices it then has. */
private val RoomyWidth = 560.dp
private val RoomyHeight = 600.dp
private const val MOST_PINNED = 6

/** What was played before the vote. A rider of either kind keeps its player from voting. */
private enum class Played { Imperial, Rider, Prediction }

/** The agendas of a round, one at a time, and the way to the next round. */
@Composable
fun AgendaPanel(state: GameState, onAct: (Command) -> Unit) {
    val open = state.agenda.open
    // The dock holds another act in the same place once the vote moves on, so a second tap must not reach it.
    val busy = rememberHandover(listOf<Any?>(open == null, state.voter(), state.agendasThisRound().size)).moving
    if (open == null) BetweenAgendas(state, onAct, busy) else OnTheTable(state, open, onAct, busy)
}

@Composable
private fun Scrolling(
    dock: (@Composable DockScope.() -> Unit)?,
    hint: String?,
    busy: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) = ActionPane(dock, hint, busy) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** While something is typed there is no dock, as what the keyboard leaves is for the field and what it finds. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BetweenAgendas(state: GameState, onAct: (Command) -> Unit, busy: Boolean) {
    val resolved = state.agendasThisRound()
    val numbers = state.agendaNumbers()
    val done = state.agendasDone()
    var name by remember(resolved.size) { mutableStateOf("") }
    var type by remember(resolved.size) { mutableStateOf(AgendaType.Directive) }
    var kind by remember(resolved.size) { mutableStateOf(AgendaOutcome.ForAgainst) }

    val typing = WindowInsets.isImeVisible
    val again = state.secondVote()
    // Read here, so that the act says what was on the screen.
    val typedName = name.trim()
    val typedType = type
    val typedKind = kind
    val found = if (typedName.isEmpty()) emptyList() else state.agendaCards(typedName)
    val named = { card: Agenda -> card.name.equals(typedName, ignoreCase = true) }
    // A card named in full goes first, however many others hold its name.
    val offered = found.sortedByDescending(named).take(MOST_OFFERED)
    // The card that is meant for certain: the one named in full, or the only one found.
    val meant = offered.firstOrNull()?.takeIf { named(it) || found.size == 1 }
    // Whether an agenda is the next thing to do.
    val due = done < AGENDAS_PER_ROUND && again == null
    // Whether what is typed is an agenda of its own, and the next thing to do.
    val ownDue = due && !typing && typedName.isNotEmpty() && offered.isEmpty()
    val openTyped = { onAct { openAgenda(typedName, typedType, typedKind) } }
    val startText = "Start round ${state.round.number + 1}"
    val start = { onAct { nextRound() } }
    val brass: Pair<String, () -> Unit>? = when {
        typing -> null
        again != null -> Pair("Vote again on ${again.name}") { onAct { openSecondVote() } }
        !due -> Pair(startText, start)
        meant != null -> Pair("Open ${meant.name}") { onAct { openAgenda(meant) } }
        ownDue -> Pair("Open agenda", openTyped)
        else -> null
    }
    Scrolling(
        dock = if (brass != null) {
            {
                Acts(null) { PrimaryButton(brass.first, brass.second, Modifier.fillMaxWidth()) }
            }
        } else {
            null
        },
        hint = "Find the agenda that was read out".takeIf { brass == null && !typing },
        busy = busy,
    ) {
        Text("Agenda ${done + 1}", style = MaterialTheme.typography.headlineLarge)
        SearchField("Card or name", name) { name = it }
        offered.forEach { card ->
            QuietButton(card.name, { onAct { openAgenda(card) } }, Modifier.fillMaxWidth())
        }
        Chips(listOf(AgendaType.Law to "Law", AgendaType.Directive to "Directive"), type) { type = it }
        Chips(
            listOf(
                AgendaOutcome.ForAgainst to "For/Against",
                AgendaOutcome.ElectPlayer to "A player",
                AgendaOutcome.ElectPlanet to "A planet or name",
            ),
            kind,
        ) { kind = it }
        if (!ownDue) {
            // Beside a card that was found, the typed text opens quietly and says what it leaves out.
            val openText = if (offered.isEmpty()) "Open agenda" else "Open without a card"
            QuietButton(openText, openTyped, Modifier.fillMaxWidth())
        }
        resolved.forEachIndexed { index, resolution ->
            val title = title(resolution.name, numbers[index])
            Marked(
                state,
                (resolution.outcome as? Choice.Player)?.seat,
                "$title: ${state.word(resolution.outcome)}",
                MaterialTheme.typography.titleLarge,
            )
        }
        // Under what is typed a slip would end the phase.
        if ((due || again != null) && !typing) {
            Section("Leave early") {
                ListRow(startText, start, trailing = { Chevron() })
            }
        }
    }
}

@Composable
private fun OnTheTable(state: GameState, open: OpenAgenda, onAct: (Command) -> Unit, busy: Boolean) {
    var riding by remember(open) { mutableStateOf(false) }
    // A seat that is not asked and is voting all the same.
    var anyway by remember(open) { mutableStateOf<SeatId?>(null) }
    // A vote already cast, opened again.
    var changing by remember(open) { mutableStateOf<Vote?>(null) }
    val cast = changing
    val voter = cast?.seat ?: anyway ?: state.voter()
    // Riders come before the first vote.
    val onRide = { riding = true }.takeIf { open.votes.isEmpty() }
    val votes = @Composable {
        CastVotes(state, open) {
            anyway = null
            changing = it
        }
    }
    val nonVoters = @Composable {
        NonVoters(state, open, except = anyway) {
            changing = null
            anyway = it
        }
    }
    when {
        riding -> RiderForm(state, open, onAct, busy) { riding = false }

        voter == null -> Voted(state, open, onAct, busy, votes) {
            onRide?.let { RiderButton(it) }
            nonVoters()
        }

        else -> {
            val back = {
                changing = null
                anyway = null
            }
            val onCancel = back.takeIf { cast != null || anyway != null }
            Ballot(state, open, voter, onAct, busy, onCancel, onRide, cast, votes, nonVoters)
        }
    }
}

/** What is voted on and how it stands. */
@Composable
private fun About(state: GameState, open: OpenAgenda) {
    val type = MaterialTheme.typography
    Text(title(open.name, state.agendasDone() + 1), style = type.titleLarge)
    open.card
        ?.let { id -> state.agendaCards("").firstOrNull { it.id == id } }
        ?.let { Text(it.summary, style = type.bodyMedium) }
    Tally(state, open)
    Riders(state, open)
}

@Composable
private fun RiderButton(onRide: () -> Unit) = QuietButton("Rider or prediction", onRide, Modifier.fillMaxWidth())

/** The seats that are not asked for a vote, and why, that have not voted all the same. */
@Composable
private fun NonVoters(state: GameState, open: OpenAgenda, except: SeatId?, onAnyway: (SeatId) -> Unit) {
    val voted = open.votes.map { it.seat }
    state.nonVoters().filter { it != except && it !in voted }.forEach { seat ->
        QuietButton("${state.nameOf(seat)} votes anyway", { onAnyway(seat) }, Modifier.fillMaxWidth())
        state.voteBar(seat)?.let { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Riders(state: GameState, open: OpenAgenda) {
    open.riders.forEach { rider ->
        val called = rider.name.ifEmpty { if (rider.barsVote) "rider" else "" }
        val note = if (called.isEmpty()) "" else " ($called)"
        Marked(
            state,
            rider.seat,
            "${state.nameOf(rider.seat)} predicts ${state.word(rider.prediction)}$note",
            MaterialTheme.typography.bodyLarge,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RiderForm(
    state: GameState,
    open: OpenAgenda,
    onAct: (Command) -> Unit,
    busy: Boolean,
    onCancel: () -> Unit,
) {
    var seat by remember { mutableStateOf<SeatId?>(null) }
    var prediction by remember { mutableStateOf<Choice?>(null) }
    var played by remember { mutableStateOf(Played.Rider) }
    val rider = seat
    val outcome = prediction
    val imperial = played == Played.Imperial
    val bars = played == Played.Rider
    val add = {
        // The rider changes the agenda, which closes the form; a rider that is not done leaves it filled in.
        if (rider != null && outcome != null) onAct { playRider(rider, outcome, imperial, bars = bars) }
    }
    Scrolling(
        dock = if (WindowInsets.isImeVisible) {
            null
        } else {
            {
                Acts({ SecondaryButton("Cancel", onCancel, Modifier.fillMaxWidth()) }) {
                    PrimaryButton("Add", add, Modifier.fillMaxWidth(), enabled = rider != null && outcome != null)
                }
            }
        },
        hint = null,
        busy = busy,
    ) {
        About(state, open)
        Text("Who plays it?", style = MaterialTheme.typography.titleLarge)
        state.seatsPlaying().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach {
                    Option(state, Choice.Player(it.id), it.id == seat, Modifier.weight(1f)) { seat = it.id }
                }
            }
        }
        Text("Predicted outcome", style = MaterialTheme.typography.titleLarge)
        Choosing(state, open, prediction) { prediction = it }
        Chips(
            listOf(
                Played.Imperial to "Imperial Rider",
                Played.Rider to "Other rider",
                Played.Prediction to "Prediction only",
            ),
            played,
        ) { played = it }
    }
}

@Composable
private fun Tally(state: GameState, open: OpenAgenda) {
    val tally = state.tally()
    val shown = if (open.kind == AgendaOutcome.ForAgainst) {
        listOf(Choice.For, Choice.Against)
    } else {
        tally.keys.toList()
    }
    val style = MaterialTheme.typography.headlineSmall
    if (shown.isEmpty()) {
        Text("No votes yet", style = style)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        shown.forEach {
            Marked(state, (it as? Choice.Player)?.seat, "${state.word(it)} ${tally[it] ?: 0}", style)
        }
    }
}

/** Who has voted what; a tap opens the vote again. */
@Composable
private fun CastVotes(state: GameState, open: OpenAgenda, onChange: (Vote) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        open.votes.forEach { vote ->
            val backed = vote.choice?.let { state.backing(it, vote.votes) } ?: "abstains"
            AssistChip(
                { onChange(vote) },
                { Text("${state.nameOf(vote.seat)}: $backed") },
                Modifier.tappable(),
                leadingIcon = { state.seat(vote.seat)?.let { SeatGlyph(it.color) } },
            )
        }
    }
}

/**
 * The ballot of [voter]. With the vote it has [cast], it opens filled in and replaces that one. Cast and Abstain stand
 * below what scrolls; where there is room for it the whole ballot does. The keyboard, up for a name, gets that room.
 * [votes], those cast so far, scroll. So do [nonVoters], unless the ballot is pinned: it leaves what scrolls too little
 * height for them, so they stand with it, beside the number pad.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ballot(
    state: GameState,
    open: OpenAgenda,
    voter: SeatId,
    onAct: (Command) -> Unit,
    busy: Boolean,
    onCancel: (() -> Unit)?,
    onRide: (() -> Unit)?,
    cast: Vote?,
    votes: @Composable () -> Unit,
    nonVoters: @Composable () -> Unit,
) = BoxWithConstraints {
    // Keyed on the agenda, so both start over after each vote and after an undo.
    var choice by remember(open, voter, cast) { mutableStateOf(cast?.choice) }
    // A vote opened again starts from what was cast, a new one or an abstention from the planets.
    var typed by remember(open, voter, cast) { mutableStateOf(cast?.votes?.takeIf { it > 0 }) }
    val fromPlanets = state.votesFromPlanets(voter)
    val count = typed ?: fromPlanets ?: 0
    val onVotes = { padded: Int -> typed = if (typed == null) typedOver(count, padded) else padded }
    val typing = WindowInsets.isImeVisible
    // Names to vote for grow in number and have a field, so they scroll.
    val named = open.isNamed()
    val choices = state.choices().size
    val roomy = !typing && maxWidth >= RoomyWidth && maxHeight >= RoomyHeight && (named || choices <= MOST_PINNED)

    val choosing = @Composable { perRow: Int -> Choosing(state, open, choice, perRow) { choice = it } }
    val waiting = @Composable { if (cast == null) Waiting(state, open, voter) }
    val planets = @Composable {
        fromPlanets?.let { Text("From tracked planets: $it", style = MaterialTheme.typography.bodyMedium) }
    }
    val awaited = when {
        choice == null -> "Choose an outcome"
        count == 0 -> "Enter the votes"
        else -> null
    }
    // A vote opened again has a way back besides the two that replace it.
    val back = onCancel?.takeIf { cast != null }
    ActionPane(
        dock = if (typing) {
            null
        } else if (roomy) {
            {
                Voter(state, voter, cast)
                if (!named) choosing(if (choices > 4) 3 else 2)
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                        // No height of its own, so that the pad beside it sets the row's.
                        Column(Modifier.weight(1f).height(0.dp).verticalScroll(rememberScrollState())) {
                            // Here it takes no height from what is voted on.
                            awaited?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            planets()
                            nonVoters()
                            waiting()
                        }
                        onRide?.let { RiderButton(it) }
                        back?.let { SecondaryButton("Back", it, Modifier.fillMaxWidth()) }
                        CastOrAbstain(voter, choice, count, cast, onAct, onCancel)
                    }
                    NumberPad(count, onVotes)
                }
            }
        } else {
            {
                back?.let { Tiles { SecondaryButton("Back", it, Modifier.weight(1f)) } }
                CastOrAbstain(voter, choice, count, cast, onAct, onCancel)
            }
        },
        hint = awaited?.takeIf { !typing && !roomy },
        busy = busy,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            About(state, open)
            if (!roomy) {
                Voter(state, voter, cast)
                waiting()
            }
            // The same call with and without the keyboard, which would close if its field were a new one.
            if (named || !roomy) choosing(2)
            if (!roomy) {
                planets()
                NumberPad(count, onVotes, Modifier.fillMaxWidth())
                onRide?.let { RiderButton(it) }
            }
            votes()
            if (!roomy) nonVoters()
        }
    }
}

@Composable
private fun Voter(state: GameState, voter: SeatId, cast: Vote?) {
    val does = if (cast == null) "votes" else "changes the vote"
    Marked(state, voter, "${state.nameInVote(voter)} $does", MaterialTheme.typography.displaySmall)
}

/** Who votes after [voter]. */
@Composable
private fun Waiting(state: GameState, open: OpenAgenda, voter: SeatId) {
    val voted = open.votes.map { it.seat }.toSet()
    val waiting = state.votingOrder().filter { it != voter && it !in voted }
    if (waiting.isEmpty()) return
    val style = MaterialTheme.typography.bodyLarge
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("then", style = style)
        waiting.forEach { Marked(state, it, state.nameInVote(it), style) }
    }
}

/** With the vote already [cast], both replace it; as it was is no act, and the ballot just closes. */
@Composable
private fun DockScope.CastOrAbstain(
    voter: SeatId,
    choice: Choice?,
    votes: Int,
    cast: Vote?,
    onAct: (Command) -> Unit,
    onCancel: (() -> Unit)?,
) {
    val tick = rememberTick()
    val confirm = {
        if (choice != null) {
            tick()
            // The seat drawn here: a second tap cannot vote for the next one.
            if (cast == null) {
                onAct { castVote(choice, votes, voter) }
            } else {
                if (choice == cast.choice && votes == cast.votes) onCancel?.invoke()
                onAct { changeVote(choice, votes, voter) }
            }
        }
    }
    val abstaining = {
        if (cast == null) {
            onAct { abstain(voter) }
        } else {
            if (cast.choice == null) onCancel?.invoke()
            onAct { changeVote(null, 0, voter) }
        }
    }
    val wide = Modifier.fillMaxWidth()
    Acts(
        secondary = {
            // Who does not vote cannot abstain either: the way out is back to the one whose turn it is.
            if (cast == null && onCancel != null) {
                SecondaryButton("Back", onCancel, wide)
            } else {
                SecondaryButton("Abstain", abstaining, wide)
            }
        },
        primary = { PrimaryButton("Cast", confirm, wide, enabled = choice != null && votes > 0) },
    )
}

/**
 * [padded] is what the number pad makes of [filledIn], a number nobody typed. A digit starts a new number instead of
 * being added to it; Delete and Clear do as they say.
 */
private fun typedOver(filledIn: Int, padded: Int) = if (filledIn > 0 && padded / 10 == filledIn) padded % 10 else padded

/** What the voter can back: the two sides, the seats, or a name. */
@Composable
private fun Choosing(
    state: GameState,
    open: OpenAgenda,
    chosen: Choice?,
    perRow: Int = 2,
    onChoose: (Choice?) -> Unit,
) {
    when (open.kind) {
        AgendaOutcome.ForAgainst, AgendaOutcome.ElectPlayer -> state.choices().chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { Option(state, it, it == chosen, Modifier.weight(1f)) { onChoose(it) } }
            }
        }

        else -> {
            var typed by remember(open) { mutableStateOf("") }
            val named = state.choices()
            named.forEach {
                Option(state, it, it == chosen, Modifier.fillMaxWidth()) {
                    typed = ""
                    onChoose(it)
                }
            }
            NameEntry(state, typed, named) {
                typed = it
                onChoose(it.trim().takeIf(String::isNotEmpty)?.let(Choice::Named))
            }
        }
    }
}

/** A field for a name nobody has voted for yet, with what it may be. */
@Composable
private fun NameEntry(state: GameState, typed: String, named: List<Choice>, onType: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    SearchField("Name", typed, onType)
    if (typed.isBlank() && state.suggestions("").size > SHORT_LIST) return
    val taken = named.map { state.word(it) } + typed
    val offered = state.suggestions(typed.trim()).filter { it !in taken }.take(MOST_OFFERED)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        offered.forEach {
            QuietButton(it, {
                keyboard?.hide() // The keyboard makes way for the votes.
                onType(it)
            })
        }
    }
}

/** Everyone has voted: [votes], the outcome to record, and [more] that can still change it. */
@Composable
private fun Voted(
    state: GameState,
    open: OpenAgenda,
    onAct: (Command) -> Unit,
    busy: Boolean,
    votes: @Composable () -> Unit,
    more: @Composable () -> Unit,
) {
    // An outcome waiting for who controls the planet, before it is recorded.
    var pending by remember(open) { mutableStateOf<Choice?>(null) }
    val record = { outcome: Choice ->
        if (state.needsPointFor()) pending = outcome else onAct { resolveAgenda(outcome) }
    }
    val elected = pending
    val leading = state.leading()
    val winner = leading.singleOrNull()
    val speaker = state.nameOf(state.speaker())
    Scrolling(
        dock = if (winner != null && elected == null) {
            {
                Acts(null) {
                    PrimaryButton("Record ${state.word(winner)}", { record(winner) }, Modifier.fillMaxWidth())
                }
            }
        } else {
            null
        },
        hint = when {
            winner != null || elected != null -> null
            leading.isEmpty() -> "No votes: $speaker, the speaker, decides"
            else -> "Tie: $speaker, the speaker, decides"
        },
        busy = busy,
    ) {
        About(state, open)
        votes()
        when {
            elected != null ->
                WhoControls(state, elected, { seat -> onAct { resolveAgenda(elected, seat) } }) { pending = null }

            winner != null -> OtherOutcomes(state, open, listOf(winner), record)

            else -> SpeakerDecides(state, open, leading, record)
        }
        more()
    }
}

/** Among those [leading]; when nobody voted, anything. */
@Composable
private fun SpeakerDecides(state: GameState, open: OpenAgenda, leading: List<Choice>, onRecord: (Choice) -> Unit) {
    val speaker = state.speaker()
    Marked(
        state,
        speaker,
        "No majority: ${state.nameOf(speaker)}, the speaker, decides",
        MaterialTheme.typography.titleLarge,
    )
    val offered = leading.ifEmpty { state.choices() }
    offered.forEach { OutcomeButton(state, "Speaker: ", it, onRecord) }
    if (leading.isNotEmpty()) {
        OtherOutcomes(state, open, offered, onRecord)
    } else if (open.isNamed()) {
        var typed by remember(open) { mutableStateOf("") }
        NameEntry(state, typed, offered) { typed = it }
        if (typed.isNotBlank()) OutcomeButton(state, "Speaker: ", Choice.Named(typed.trim()), onRecord)
    }
}

/** Whether what is elected is a name that can be typed. */
private fun OpenAgenda.isNamed() = kind != AgendaOutcome.ForAgainst && kind != AgendaOutcome.ElectPlayer

/** Any outcome besides those [offered] can be recorded too, as a card can change what the votes say. */
@Composable
private fun OtherOutcomes(state: GameState, open: OpenAgenda, offered: List<Choice>, onRecord: (Choice) -> Unit) {
    val others = state.choices().filter { it !in offered }
    if (others.isEmpty() && !open.isNamed()) return
    var shown by remember(open) { mutableStateOf(false) }
    if (!shown) {
        QuietButton("Another outcome", { shown = true }, Modifier.fillMaxWidth())
        return
    }
    others.forEach { OutcomeButton(state, "Record ", it, onRecord) }
    if (open.isNamed()) {
        var typed by remember(open) { mutableStateOf("") }
        NameEntry(state, typed, offered + others) { typed = it }
        if (typed.isNotBlank()) OutcomeButton(state, "Record ", Choice.Named(typed.trim()), onRecord)
    }
}

@Composable
private fun OutcomeButton(state: GameState, lead: String, choice: Choice, onRecord: (Choice) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (choice is Choice.Player) state.seat(choice.seat)?.let { SeatGlyph(it.color) }
        QuietButton(lead + state.word(choice), { onRecord(choice) }, Modifier.weight(1f))
    }
}

@Composable
private fun WhoControls(state: GameState, planet: Choice, onPoint: (SeatId?) -> Unit, onBack: () -> Unit) {
    Text("Who controls ${state.word(planet)}?", style = MaterialTheme.typography.headlineSmall)
    state.seatsPlaying().chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { Option(state, Choice.Player(it.id), false, Modifier.weight(1f)) { onPoint(it.id) } }
        }
    }
    QuietButton("Nobody", { onPoint(null) }, Modifier.fillMaxWidth())
    QuietButton("Back", onBack, Modifier.fillMaxWidth())
}

/** Chosen, it has a lighter ground and an outline: quieter than the brass that casts it. */
@Composable
private fun Option(state: GameState, choice: Choice, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.tappable().selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.surfaceContainerHighest else colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = if (selected) BorderStroke(2.dp, colors.onSurface) else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.tappable().padding(horizontal = 12.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            if (choice is Choice.Player) state.seat(choice.seat)?.let { SeatGlyph(it.color) }
            Text(state.word(choice), style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** A line of text, with the glyph of [seat] before it when it is about a player. */
@Composable
internal fun Marked(state: GameState, seat: SeatId?, text: String, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        seat?.let(state::seat)?.let { SeatGlyph(it.color) }
        Text(text, style = style)
    }
}

@Composable
private fun <T> Chips(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(value == chosen, { onChoose(value) }, { Text(label) }, Modifier.tappable())
        }
    }
}

private fun title(name: String, number: Int) = name.ifEmpty { "Agenda $number" }

private fun GameState.nameInVote(seat: SeatId) = nameOf(seat) + if (seat == speaker()) " (speaker)" else ""

internal fun GameState.word(choice: Choice) = when (choice) {
    Choice.For -> "For"
    Choice.Against -> "Against"
    is Choice.Player -> nameOf(choice.seat)
    is Choice.Named -> choice.name
}
