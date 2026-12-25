package orrery.app.ui.agenda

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.EnteredNumber
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.NameSize
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.concerns
import orrery.app.ui.design.forName
import orrery.app.ui.design.holdsName
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.rememberTick
import orrery.app.ui.design.tilesPerRow
import orrery.app.ui.design.unlessReadOnly
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.Vote
import orrery.game.agenda.abstain
import orrery.game.agenda.backing
import orrery.game.agenda.castVote
import orrery.game.agenda.choices
import orrery.game.agenda.nonVoters
import orrery.game.agenda.onTable
import orrery.game.agenda.tally
import orrery.game.agenda.voteBar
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

/** With text larger than this a tablet has no room to hold a ballot still either. */
private const val ROOMY_TEXT = 1.3f

/** The least that is left beside the voter for the tally in a low window. */
private val TallyWidth = 120.dp

/** How many of an election's tally a head holds; more stand beside the number pad. */
private const val HEAD_HOLDS = 2

/** What the number pad takes of a low window, with the margins beside it. */
private val PadWidth = 312.dp

/** Rows of a group: the seats that are not asked for a vote, and why, that have not voted all the same. */
@Composable
internal fun NonVoters(state: GameState, onAnyway: (SeatId) -> Unit) {
    state.nonVoters().mapNotNull(state::seat).forEach { seat ->
        val vote = unlessReadOnly { onAnyway(seat.id) }
        ListRow(
            if (vote == null) seat.name else "${seat.name} votes anyway",
            vote,
            support = state.voteBar(seat.id)?.text,
            leading = { SeatGlyph(seat.color) },
            trailing = vote?.let { { Chevron() } },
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
    onCounted: (() -> Unit)?,
    onOpenBallot: (SeatId) -> Unit,
    beside: Boolean,
) = BoxWithConstraints {
    val seat = state.seat(voter) ?: return@BoxWithConstraints
    if (LocalReadOnly.current) {
        ReadBallot(state, open, seat, onOpenBallot, beside)
        return@BoxWithConstraints
    }
    val draft = rememberBallotDraft(state, open, voter, cast = null, LocalHalfVote.current)
    val typing = WindowInsets.isImeVisible
    // Names to vote for grow in number and have a field, so they scroll.
    val named = open.isNamed()
    val count = if (named) 0 else state.choices().size
    val scale = LocalDensity.current.fontScale
    val roomy = !typing && maxHeight >= RoomyHeight && scale <= ROOMY_TEXT &&
        maxWidth >= if (count > MOST_IN_THREES) RoomyWidthInFours else RoomyWidth
    val low = LocalLow.current && maxWidth >= RoomyWidth
    val election = open.question() != null
    val many = election && state.tally().size > HEAD_HOLDS
    // The pad keeps its number only where all of its keys fit below it.
    val numbered = !low || numberFits(maxHeight)
    val perRow = when {
        low -> if (count > 4 && maxWidth >= LowWidthInThrees) 3 else 2
        !roomy -> tilesPerRow()
        count > MOST_IN_THREES -> 4
        count > 4 -> 3
        else -> 2
    }

    val soFar = @Composable { if (!beside) SoFar(state, open, voter, onOpenBallot) }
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
    val on = state.onTable()
    val acts: @Composable DockScope.() -> Unit = {
        val tick = rememberTick()
        Acts(
            secondary = { SecondaryButton("Abstain", { onAct { abstain(voter, on) } }, Modifier.fillMaxWidth()) },
            primary = {
                Cast(draft, other = seat.takeUnless { concerns(it.id) }) { choice, number ->
                    tick()
                    // The seat and agenda drawn here: a second tap cannot vote for the next one.
                    onAct { castVote(choice, number, voter, on) }
                }
            },
        )
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val width = this@BoxWithConstraints.maxWidth - if (low) PadWidth else 0.dp
            val tallyBeside = low && (!election || voterLeaves(seat, width) >= TallyWidth)
            ActionPane(
                dock = when {
                    typing -> null

                    // On the line of the acts, which are too narrow here for half of it to go to the hint.
                    low -> {
                        {
                            if (!numbered) SmallNumber { EnteredNumber(draft.votes) }
                            Awaited(draft, Modifier.widthIn(max = 88.dp * scale))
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
                                        onRide?.let { BeforeVoting(it, onCounted) }
                                        NonVoters(state, onOpenBallot)
                                    }
                                }
                                if (many) Elected(state, open)
                                soFar()
                                Summary(state, open)
                                Riders(state, open)
                            }
                        }
                    }
                },
                hint = draft.awaited?.takeIf { !typing && !roomy && !low },
                busy = busy,
                // A long tally has its room beside the pad, where all of it can be read.
                head = if (roomy) ({ RoomyHead(state, open, seat, tallied = !many) }) else null,
                scrolls = !roomy || named,
            ) {
                // Close together, and what only informs last, to have the number pad in sight whenever it can be.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!roomy) {
                        Column(Modifier.bringIntoViewRequester(head), Arrangement.spacedBy(8.dp)) {
                            if (low) {
                                if (tallyBeside) {
                                    RoomyHead(state, open, seat)
                                } else {
                                    // Without the question, which the names below put clearly enough.
                                    Voter(seat)
                                }
                            } else {
                                StandingAndVoter(state, open, seat)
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
                        // Under what there is to choose, where a low window has no room for it above.
                        if (low && !tallyBeside) Standing(state, open)
                        Summary(state, open)
                        Riders(state, open)
                    }
                }
                if (!roomy) {
                    if (onRide != null) {
                        Section("Before the first vote") {
                            RiderButton(onRide)
                            onCounted?.let { CountedButton(it) }
                        }
                    }
                    soFar()
                    if (barred) Section("Not asked to vote") { NonVoters(state, onOpenBallot) }
                }
            }
        }
        if (low && !typing) LowPad(draft, numbered)
    }
}

/**
 * The rows of a ballot that stands still: on one line, so that what informs below keeps its place beside the number
 * pad, unless a half is too narrow for the words.
 */
@Composable
private fun BeforeVoting(onRide: () -> Unit, onCounted: (() -> Unit)?) = BoxWithConstraints {
    val style = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) {
        // Half the line, less the sides of a row, its chevron and the space before that.
        ((maxWidth - 2.dp) / 2 - (32 + 20 + 12).dp).roundToPx()
    }
    val halved = onCounted != null &&
        listOf("Rider or prediction", "Counted at the table").all { measurer.holdsName(it, style, room) }
    if (halved) {
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(2.dp)) {
            val half = Modifier.weight(1f).fillMaxHeight()
            RiderButton(onRide, half)
            CountedButton(onCounted, half)
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RiderButton(onRide)
            onCounted?.let { CountedButton(it) }
        }
    }
}

/** The ballot of a game that is only looked at: what is voted on, by whom and how it stands, with nothing to choose. */
@Composable
private fun ReadBallot(
    state: GameState,
    open: OpenAgenda,
    voter: Seat,
    onOpenBallot: (SeatId) -> Unit,
    beside: Boolean,
) = ActionPane(dock = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StandingAndVoter(state, open, voter)
        Summary(state, open)
        Riders(state, open)
    }
    if (!beside) SoFar(state, open, voter.id, onOpenBallot)
    if (state.nonVoters().isNotEmpty()) Section("Not asked to vote") { NonVoters(state, onOpenBallot) }
}

@Composable
private fun StandingAndVoter(state: GameState, open: OpenAgenda, voter: Seat) {
    Standing(state, open)
    val speaker = "Speaker".takeIf { voter.id == state.speaker() }
    StageHead(voter.copy(name = "${voter.name} votes"), support = speaker, next = null)
}

/** The votes cast so far and who is next. */
@Composable
private fun SoFar(state: GameState, open: OpenAgenda, voter: SeatId, onOpenBallot: (SeatId) -> Unit) {
    if (open.votes.isNotEmpty()) {
        Section("Votes so far") { CastVotes(state, open) { onOpenBallot(it.seat) } }
    }
    Waiting(state, open, voter)
}

/** On what, and who votes. An election needs the height for its choices, so there the two stand side by side. */
@Composable
private fun RoomyHead(state: GameState, open: OpenAgenda, voter: Seat, tallied: Boolean = true) {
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
            tallied,
        )
    }
}

/** Lower than a [StageHead], which would push the ballot out of sight. */
@Composable
private fun Voter(voter: Seat) = rememberHandover(voter).content {
    Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        SeatGlyph(it.color)
        val style = MaterialTheme.typography.displaySmall
        Text(
            "${it.name} votes",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            autoSize = NameSize(style.fontSize),
            style = style.forName(),
        )
    }
}

/** What the line that says who votes leaves of [width]. */
@Composable
private fun voterLeaves(voter: Seat, width: Dp): Dp {
    val style = MaterialTheme.typography.displaySmall
    val measurer = rememberTextMeasurer()
    val line = measurer.measure("${voter.name} votes", style, softWrap = false).size.width
    // The margins, the glyph, and the gaps to it and to the tally.
    return width - with(LocalDensity.current) { line.toDp() } - (32 + 24 + 8 + 24).dp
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
