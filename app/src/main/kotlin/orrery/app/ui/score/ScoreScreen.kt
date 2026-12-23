package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.touchTarget
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.Standing
import orrery.game.score.contender
import orrery.game.score.deckSpent
import orrery.game.score.endGame
import orrery.game.score.leader
import orrery.game.score.levelAtEnd
import orrery.game.score.reopenGame
import orrery.game.score.standings
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/**
 * The standings, and why they are so. A tap on a seat opens its ledger: in the place of the board, or on a tablet under
 * the seat, beside the objectives.
 */
@Composable
fun ScoreScreen(state: GameState, onAct: (Command) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val seat = open?.let { state.seat(SeatId(it)) }
    val close = { open = null }
    if (LocalExpanded.current) {
        SideBySide(state, seat, onAct, onOpen = { open = it?.index })
    } else if (seat != null) {
        LedgerPane(state, seat, onAct, close)
    } else {
        ScrollingPane {
            Section("Standings", action = { Target(state) }) {
                state.standings().forEachIndexed { index, standing ->
                    StandingRow(state, index, standing) { open = standing.seat.id.index }
                }
            }
            ObjectiveBoard(state, onAct, state.setup.seats)
            GameSection(state, onAct)
        }
    }
}

@Composable
private fun SideBySide(state: GameState, open: Seat?, onAct: (Command) -> Unit, onOpen: (SeatId?) -> Unit) =
    Row(Modifier.fillMaxSize()) {
        Pane(Modifier.weight(2f)) {
            OpenStandings(state, open, onAct, onOpen)
            GameSection(state, onAct)
        }
        Pane(Modifier.weight(3f)) { ObjectiveBoard(state, onAct, state.setup.seats) }
    }

@Composable
private fun Pane(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxHeight()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 16.dp)
        .wrapContentWidth(Alignment.Start)
        .widthIn(max = 640.dp),
    Arrangement.spacedBy(24.dp),
    content = content,
)

/** The standings with the ledger of the [open] seat between its row and the next. */
@Composable
private fun OpenStandings(state: GameState, open: Seat?, onAct: (Command) -> Unit, onOpen: (SeatId?) -> Unit) {
    val standings = state.standings()
    val upTo = standings.indexOfFirst { it.seat.id == open?.id }.takeIf { it >= 0 } ?: standings.lastIndex
    val row = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(open?.id) {
        if (open == null) return@LaunchedEffect
        withFrameNanos {} // The ledger is laid out by then.
        row.bringIntoView(size.run { Rect(0f, 0f, width.toFloat(), height * LEDGER_IN_SIGHT) })
    }
    // As high as "Edit" beside it, so that the two headings stand on one line.
    val beside = if (state.score.revealed.isEmpty()) Modifier else Modifier.heightIn(min = touchTarget())
    Section("Standings", action = { Target(state, beside.wrapContentHeight()) }) {
        standings.take(upTo + 1).forEachIndexed { index, standing ->
            if (standing.seat.id == open?.id) {
                val here = Modifier.bringIntoViewRequester(row).onSizeChanged { size = it }
                OpenRow(state, index, standing, here) { onOpen(null) }
            } else {
                StandingRow(state, index, standing) { onOpen(standing.seat.id) }
            }
        }
    }
    if (open != null) Ledger(state, open, onAct) { onOpen(null) }
    val rest = standings.drop(upTo + 1)
    if (rest.isNotEmpty()) {
        Section(null) {
            rest.forEachIndexed { index, standing ->
                StandingRow(state, upTo + 1 + index, standing) { onOpen(standing.seat.id) }
            }
        }
    }
}

/** How much of the ledger to scroll to when it opens, in heights of the seat's row. */
private const val LEDGER_IN_SIGHT = 5f

@Composable
private fun Target(state: GameState, modifier: Modifier = Modifier) =
    Text("to ${state.setup.ruleset.config.vpTarget} points", modifier, style = MaterialTheme.typography.bodyMedium)

private fun Modifier.ranked(index: Int, standing: Standing) =
    semantics { contentDescription = "${index + 1}. ${standing.seat.name} ${standing.points}" }

private fun GameState.winnerWord(seat: Seat): String? = "Winner".takeIf { seat.id == score.winner }

@Composable
private fun StandingRow(state: GameState, index: Int, standing: Standing, onOpen: () -> Unit) = SeatRow(
    standing.seat,
    if (state.isEliminated(standing.seat.id)) SeatState.Out else SeatState.Waiting,
    Modifier.ranked(index, standing),
    support = state.winnerWord(standing.seat),
    points = standing.points,
    onClick = onOpen,
    trailing = { Chevron() },
    pointsDescription = true,
)

@Composable
private fun OpenRow(state: GameState, index: Int, standing: Standing, modifier: Modifier, onClose: () -> Unit) =
    ListRow(
        standing.seat.name,
        onClose,
        modifier.ranked(index, standing),
        support = "Eliminated".takeIf { state.isEliminated(standing.seat.id) } ?: state.winnerWord(standing.seat),
        leading = { SeatGlyph(standing.seat.color, Modifier.size(28.dp)) },
        trailing = {
            Text("${standing.points}", style = MaterialTheme.typography.headlineSmall)
            Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp))
        },
        selected = true,
    )

/**
 * The end of the game, where it can be had: taken back, or declared although the table chose to play on, or because no
 * card is left to reveal.
 */
@Composable
private fun GameSection(state: GameState, onAct: (Command) -> Unit) {
    val winner = state.score.winner
    if (winner != null) {
        Section("Game") {
            ListRow("Reopen game", { onAct { reopenGame() } }, support = "${state.nameOf(winner)} has won")
        }
        return
    }
    // Several where they are level on points: the table may not keep the sheets the tie break is read from.
    val contenders = state.levelAtEnd().map { it.seat }.ifEmpty { listOfNotNull(state.contender()) }
    val spent = contenders.isEmpty() && state.deckSpent()
    val winners = if (spent) listOf(state.leader()) else contenders
    if (winners.isEmpty()) return
    Section("Game") {
        winners.mapNotNull(state::seat).forEach { seat ->
            ListRow(
                "End the game: ${seat.name} wins",
                { onAct { endGame(seat.id) } },
                support = "No card left to reveal".takeIf { spent },
                leading = { SeatGlyph(seat.color) },
            )
        }
    }
}
