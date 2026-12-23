package orrery.app.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.NumberPad
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.rememberTick
import orrery.app.ui.design.sideMargin
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.Vote
import orrery.game.agenda.abstain
import orrery.game.agenda.backing
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.choices
import orrery.game.agenda.nonVoters
import orrery.game.agenda.voteBar
import orrery.game.agenda.votesFromPlanets
import orrery.game.agenda.votingOrder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.speaker
import orrery.game.setup.seat

/** The least a pane needs for a whole ballot to stand still, and for one with more than [MOST_IN_THREES] to choose. */
private val RoomyWidth = 560.dp
private val RoomyWidthInFours = 700.dp
private val RoomyHeight = 600.dp
private const val MOST_IN_THREES = 6

/** The least a low pane needs for three to choose from on a line beside the number pad. */
private val LowWidthInThrees = 800.dp

/** Rows of a group: the seats that are not asked for a vote, and why, that have not voted all the same. */
@Composable
internal fun NonVoters(state: GameState, onAnyway: (SeatId) -> Unit) {
    state.nonVoters().mapNotNull(state::seat).forEach { seat ->
        ListRow(
            "${seat.name} votes anyway",
            { onAnyway(seat.id) },
            support = state.voteBar(seat.id)?.text,
            leading = { SeatGlyph(seat.color) },
            trailing = { Chevron() },
        )
    }
}

/** Rows of a group: who has voted what. The menu opens a vote again. */
@Composable
internal fun CastVotes(state: GameState, open: OpenAgenda, onChange: (Vote) -> Unit) {
    open.votes.forEach { vote ->
        val seat = state.seat(vote.seat) ?: return@forEach
        SeatRow(
            seat,
            SeatState.Waiting,
            support = vote.choice?.let { state.backing(it, vote.votes) } ?: "abstains",
            trailing = { RowMenu(seat.name, listOf(MenuAct("Change vote") { onChange(vote) })) },
        )
    }
}

/**
 * A vote as it is made up. One opened again starts from what was [cast]; a new one, or an abstention, from what the
 * voter has [fromPlanets].
 */
@Stable
private class Draft(cast: Vote?, val fromPlanets: Int?) {
    var choice by mutableStateOf(cast?.choice)
    private var typed by mutableStateOf(cast?.votes?.takeIf { it > 0 })
    val votes: Int get() = typed ?: fromPlanets ?: 0

    /** What it still needs before it can be cast. */
    val awaited: String?
        get() = when {
            choice == null -> "Choose an outcome"
            votes == 0 -> "Enter the votes"
            else -> null
        }

    /** [padded] is what the number pad makes of [votes]. */
    fun type(padded: Int) {
        typed = if (typed == null) typedOver(votes, padded) else padded
    }
}

/** Starts over with each voter, after each vote and after an undo. */
@Composable
private fun rememberDraft(state: GameState, open: OpenAgenda, voter: SeatId, cast: Vote?): Draft {
    val fromPlanets = state.votesFromPlanets(voter)
    return remember(open, voter, cast, fromPlanets) { Draft(cast, fromPlanets) }
}

/**
 * The ballot of [voter]. Cast and Abstain stand below what scrolls; where there is room for it the whole ballot does,
 * and what else there is to tap stands beside the number pad. A phone on its side has the pad beside all the rest, and
 * one upright scrolls to it once an outcome is chosen. The keyboard, up for a name, gets that room. The votes cast so
 * far and who is next are left out when they stand [beside] this.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Ballot(
    state: GameState,
    open: OpenAgenda,
    voter: SeatId,
    onAct: (Command) -> Unit,
    busy: Boolean,
    onRide: (() -> Unit)?,
    onOpenBallot: (SeatId) -> Unit,
    beside: Boolean,
) = BoxWithConstraints {
    val seat = state.seat(voter) ?: return@BoxWithConstraints
    val draft = rememberDraft(state, open, voter, cast = null)
    val typing = WindowInsets.isImeVisible
    // Names to vote for grow in number and have a field, so they scroll.
    val named = open.isNamed()
    val count = if (named) 0 else state.choices().size
    val roomy = !typing && maxHeight >= RoomyHeight &&
        maxWidth >= if (count > MOST_IN_THREES) RoomyWidthInFours else RoomyWidth
    val low = LocalLow.current && maxWidth >= RoomyWidth
    val perRow = when {
        low -> if (count > 4 && maxWidth >= LowWidthInThrees) 3 else 2
        !roomy -> 2
        count > MOST_IN_THREES -> 4
        count > 4 -> 3
        else -> 2
    }

    val soFar = @Composable {
        if (!beside) {
            if (open.votes.isNotEmpty()) {
                Section("Votes so far") { CastVotes(state, open) { onOpenBallot(it.seat) } }
            }
            Waiting(state, open, voter)
        }
    }
    val head = remember { BringIntoViewRequester() }
    val pad = remember { BringIntoViewRequester() }
    LaunchedEffect(draft, draft.choice != null, typing) {
        when {
            typing -> Unit
            draft.choice != null -> pad.bringIntoView()
            else -> head.bringIntoView()
        }
    }
    val barred = state.nonVoters().isNotEmpty()
    val acts: @Composable DockScope.() -> Unit = {
        val tick = rememberTick()
        Acts(
            secondary = { SecondaryButton("Abstain", { onAct { abstain(voter) } }, Modifier.fillMaxWidth()) },
            primary = {
                Cast(draft) { choice, number ->
                    tick()
                    // The seat drawn here: a second tap cannot vote for the next one.
                    onAct { castVote(choice, number, voter) }
                }
            },
        )
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            ActionPane(
                dock = when {
                    typing -> null

                    // On the line of the acts, which are too narrow here for half of it to go to the hint.
                    low -> {
                        {
                            Awaited(draft, Modifier.widthIn(max = 88.dp))
                            acts()
                        }
                    }

                    !roomy -> acts

                    else -> {
                        {
                            if (!named) Choosing(state, open, draft.choice, perRow) { draft.choice = it }
                            val informs = !beside || open.card != null || open.riders.isNotEmpty()
                            BesidePad(draft, { acts() }, informs) {
                                if (onRide != null || barred) {
                                    Section(null) {
                                        onRide?.let { RiderButton(it) }
                                        NonVoters(state, onOpenBallot)
                                    }
                                }
                                soFar()
                                Summary(state, open)
                                Riders(state, open)
                            }
                        }
                    }
                },
                hint = draft.awaited?.takeIf { !typing && !roomy && !low },
                busy = busy,
                head = if (roomy) ({ RoomyHead(state, open, seat) }) else null,
                scrolls = !roomy || named,
            ) {
                // Close together, and what only informs last, to have the number pad in sight whenever it can be.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!roomy) {
                        Column(Modifier.bringIntoViewRequester(head), Arrangement.spacedBy(8.dp)) {
                            if (low) {
                                RoomyHead(state, open, seat)
                            } else {
                                Standing(state, open)
                                val speaker = "Speaker".takeIf { voter == state.speaker() }
                                StageHead(seat.copy(name = "${seat.name} votes"), support = speaker, next = null)
                            }
                        }
                    }
                    // The same call with and without the keyboard, which would close if its field were a new one.
                    if (named || !roomy) {
                        Section(open.question().takeIf { !roomy && !low }) {
                            Padded {
                                Choosing(state, open, draft.choice, perRow) { draft.choice = it }
                                when {
                                    roomy -> Unit

                                    low -> FromPlanets(draft)

                                    else -> Votes(
                                        draft,
                                        Modifier.fillMaxWidth().bringIntoViewRequester(pad).padding(bottom = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (!roomy) {
                        Summary(state, open)
                        Riders(state, open)
                    }
                }
                if (!roomy) {
                    onRide?.let { Section("Before the first vote") { RiderButton(it) } }
                    soFar()
                    if (barred) Section("Not asked to vote") { NonVoters(state, onOpenBallot) }
                }
            }
        }
        if (low && !typing) LowPad(draft)
    }
}

/** The number pad as high as the pane and its dock, on the dock's ground, its number small for all keys to be whole. */
@Composable
private fun LowPad(draft: Draft) = Column(
    Modifier
        .fillMaxHeight()
        .grouped()
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp),
    Arrangement.Center,
) {
    val type = MaterialTheme.typography
    MaterialTheme(typography = type.copy(displayMedium = type.headlineMedium)) { NumberPad(draft.votes, draft::type) }
}

/** On what, and who votes. An election needs the height for its choices, so there the two stand side by side. */
@Composable
private fun RoomyHead(state: GameState, open: OpenAgenda, voter: Seat) {
    val question = open.question()
    if (question == null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Standing(state, open)
            Voter(voter)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
        Column {
            Voter(voter)
            Text(question, style = MaterialTheme.typography.titleLarge)
        }
        Standing(
            state,
            open,
            Modifier.weight(1f),
            Alignment.End,
        )
    }
}

/** Lower than a [StageHead], which would push the ballot out of sight. */
@Composable
private fun Voter(voter: Seat) = rememberHandover(voter).content {
    Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        SeatGlyph(it.color)
        Text(
            "${it.name} votes",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.displaySmall,
        )
    }
}

/**
 * The number pad on the right; on the left, as high as the pad, [content], what is awaited and the [acts]. Content that
 * [informs] stands on the screen's background, which the dock leaves open there.
 */
@Composable
private fun BesidePad(
    draft: Draft,
    acts: @Composable () -> Unit,
    informs: Boolean = false,
    content: @Composable () -> Unit,
) {
    val margin = sideMargin()
    val open = if (informs) MaterialTheme.colorScheme.background else Color.Transparent
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            // No height of its own, so that the pad beside it sets the row's.
            Column(
                Modifier
                    .weight(1f)
                    .height(0.dp)
                    .drawBehind {
                        // From the edge of the screen to halfway to the pad.
                        val left = margin.toPx()
                        drawRect(open, Offset(-left, 0f), Size(left + size.width + 8.dp.toPx(), size.height))
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = if (informs) 8.dp else 0.dp),
                Arrangement.spacedBy(8.dp),
            ) { content() }
            FromPlanets(draft)
            Awaited(draft)
            acts()
        }
        NumberPad(draft.votes, draft::type)
    }
}

/** The number of votes, typed, under what the planets say. */
@Composable
private fun Votes(draft: Draft, modifier: Modifier) =
    Column(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        FromPlanets(draft)
        NumberPad(draft.votes, draft::type)
    }

@Composable
private fun FromPlanets(draft: Draft) {
    draft.fromPlanets?.let { Text("From tracked planets: $it", style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun Awaited(draft: Draft, modifier: Modifier = Modifier) {
    draft.awaited?.let { Text(it, modifier, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun Cast(draft: Draft, onCast: (Choice, Int) -> Unit) {
    val choice = draft.choice
    val votes = draft.votes
    PrimaryButton(
        "Cast",
        { if (choice != null) onCast(choice, votes) },
        Modifier.fillMaxWidth(),
        enabled = draft.awaited == null,
    )
}

/** Who votes after [voter]. */
@Composable
private fun Waiting(state: GameState, open: OpenAgenda, voter: SeatId) {
    val voted = open.votes.map { it.seat }.toSet()
    val waiting = state.votingOrder().filter { it != voter && it !in voted }
    if (waiting.isEmpty()) return
    val style = MaterialTheme.typography.bodyLarge
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Then:", style = style)
        waiting.forEach { Marked(state, it, state.nameInVote(it), style) }
    }
}

/**
 * The ballot of a [voter] whose turn it is not: one that has voted gets its vote as it was cast, to change, and one
 * that is not asked can vote anyway, but has nothing to abstain from. Whatever is cast changes the agenda, and that
 * closes the sheet.
 */
@Composable
internal fun BallotSheet(
    state: GameState,
    open: OpenAgenda,
    voter: SeatId,
    onAct: (Command) -> Unit,
    onClose: () -> Unit,
) {
    val seat = state.seat(voter) ?: return
    val cast = open.votes.firstOrNull { it.seat == voter }
    val draft = rememberDraft(state, open, voter, cast)
    val tick = rememberTick()
    // As it was is no act, so the sheet closes by itself.
    val change = { choice: Choice?, votes: Int ->
        if (cast?.choice == choice && cast?.votes == votes) onClose() else onAct { changeVote(choice, votes, voter) }
    }
    val acts = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cast != null) SecondaryButton("Abstain", { change(null, 0) }, Modifier.weight(2f))
            Column(Modifier.weight(3f)) {
                Cast(draft) { choice, votes ->
                    tick()
                    if (cast != null) change(choice, votes) else onAct { castVote(choice, votes, voter) }
                }
            }
        }
    }
    val does = if (cast == null) "votes anyway" else "changes the vote"
    val wide = LocalExpanded.current
    val act: (@Composable () -> Unit)? = if (wide) {
        null
    } else {
        {
            Awaited(draft)
            acts()
        }
    }
    Sheet("${seat.name} $does", onClose, glyph = { SeatGlyph(seat.color) }, act) {
        if (cast == null) state.voteBar(voter)?.let { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
        Section(open.question()) {
            Padded { Choosing(state, open, draft.choice, if (wide) 3 else 2) { draft.choice = it } }
            Padded {
                if (wide) BesidePad(draft, acts) {} else Votes(draft, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * [padded] is what the number pad makes of [filledIn], a number nobody typed. A digit starts a new number instead of
 * being added to it; Delete and Clear do as they say.
 */
private fun typedOver(filledIn: Int, padded: Int) = if (filledIn > 0 && padded / 10 == filledIn) padded % 10 else padded
