package orrery.app.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.NoAction
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.ReopenRow
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.hidden
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.Standing
import orrery.game.score.endGame
import orrery.game.score.standings
import orrery.game.score.stopGame
import orrery.game.score.winnerChoices
import orrery.game.setup.isEliminated
import orrery.game.setup.isPlaying
import orrery.game.setup.seat

/**
 * The standings, and why they are so. A tap on a seat opens its ledger: in the place of the board, or on a tablet under
 * the seat, beside the objectives. What is open is held, and its sheet shown, outside both layouts.
 */
@Composable
fun ScoreScreen(state: GameState, onAct: (Command) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val seat = open?.let { state.seat(SeatId(it)) }
    val close = { open = null }
    val board = rememberBoardOpen()
    var asked by rememberSaveable { mutableStateOf(false) }
    val stop = { asked = true }
    if (LocalExpanded.current) {
        SideBySide(state, seat, onAct, board, stop) { open = it?.index }
    } else if (seat != null) {
        LedgerPane(state, seat, onAct, { board.secretFor = open }, close)
    } else {
        ScrollingPane {
            Section("Standings", note = state.target()) {
                state.standings().forEachIndexed { index, standing ->
                    StandingRow(state, index, standing) { open = standing.seat.id.index }
                }
            }
            BoardSections(state, onAct, state.setup.seats, board)
            GameSection(state, onAct, stop)
        }
    }
    BoardSheets(state, onAct, board)
    // The question goes where the game can no longer be stopped, as when another device has named a winner.
    if (!state.mayStop()) asked = false
    if (asked) WinnerSheet(state, onAct) { asked = false }
}

@Composable
private fun SideBySide(
    state: GameState,
    open: Seat?,
    onAct: (Command) -> Unit,
    board: BoardOpen,
    onStop: () -> Unit,
    onOpen: (SeatId?) -> Unit,
) = Row(Modifier.fillMaxSize()) {
    Pane(Modifier.weight(2f)) {
        OpenStandings(state, open, onAct, { board.secretFor = open?.id?.index }, onOpen)
        GameSection(state, onAct, onStop)
    }
    Pane(Modifier.weight(3f)) { BoardSections(state, onAct, state.setup.seats, board) }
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
private fun OpenStandings(
    state: GameState,
    open: Seat?,
    onAct: (Command) -> Unit,
    onScoreSecret: () -> Unit,
    onOpen: (SeatId?) -> Unit,
) {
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
    val editable = state.score.revealed.isNotEmpty() && !LocalReadOnly.current
    val beside: (@Composable () -> Unit)? = if (editable) ({ NoAction() }) else null
    Section("Standings", note = state.target(), action = beside) {
        standings.take(upTo + 1).forEachIndexed { index, standing ->
            if (standing.seat.id == open?.id) {
                val here = Modifier.bringIntoViewRequester(row).onSizeChanged { size = it }
                OpenRow(state, index, standing, here) { onOpen(null) }
            } else {
                StandingRow(state, index, standing) { onOpen(standing.seat.id) }
            }
        }
    }
    if (open != null) Ledger(state, open, onAct, onScoreSecret) { onOpen(null) }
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

private fun GameState.target() = "to ${setup.ruleset.config.vpTarget} points"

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
    saidByRow = true,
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
            Text("${standing.points}", Modifier.hidden(true), style = MaterialTheme.typography.headlineSmall)
            Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp))
        },
        selected = true,
        saidByRow = true,
    )

/**
 * The end of the game: taken back, or declared although the table chose to play on, or because no card is left to
 * reveal, or because the evening is over.
 */
@Composable
private fun GameSection(state: GameState, onAct: (Command) -> Unit, onStop: () -> Unit) {
    // All of it acts; who has won stands in the standings.
    if (LocalReadOnly.current) return
    val winner = state.score.winner?.let(state::seat)
    if (winner != null) {
        Section("Game") { ReopenRow(state, winner, onAct) }
        return
    }
    val choices = state.winnerChoices()
    val (winners, spent) = choices
    if (winners.isEmpty()) {
        StopHere(state, onStop)
        return
    }
    Section("Game") {
        winners.mapNotNull(state::seat).forEach { seat ->
            ListRow(
                "End the game: ${seat.name} wins",
                { onAct { endGame(seat.id, choices) } },
                support = "No card left to reveal".takeIf { spent },
                leading = { SeatGlyph(seat.color) },
            )
        }
    }
}

@Composable
private fun StopHere(state: GameState, onStop: () -> Unit) = Section("Game") {
    val playing = state.standings().filter { state.isPlaying(it.seat.id) }
    ListRow("End the game now", onStop, support = lead(playing), trailing = { Chevron() })
}

/** Whether the table can say who has won, as [GameSection] offers it. */
@Composable
private fun GameState.mayStop() = !LocalReadOnly.current && score.winner == null && winnerChoices().seats.isEmpty()

/** A table that runs out of time says who has won; the sheet has the leader on top, but the tie break is the table's. */
@Composable
private fun WinnerSheet(state: GameState, onAct: (Command) -> Unit, onClose: () -> Unit) {
    val shown = state.standings()
    Sheet("Who has won?", onClose) {
        Section(null) {
            shown.filter { state.isPlaying(it.seat.id) }.forEach { (seat, points) ->
                ListRow(
                    "${seat.name} wins",
                    {
                        onClose()
                        onAct { stopGame(seat.id, shown) }
                    },
                    support = "$points of ${state.setup.ruleset.config.vpTarget} points",
                    leading = { SeatGlyph(seat.color) },
                )
            }
        }
    }
}

/** Who has the most points of [standings], best first. */
private fun lead(standings: List<Standing>): String {
    val most = standings.firstOrNull()?.points ?: 0
    val leaders = standings.takeWhile { it.points == most }.map { it.seat.name }
    return when {
        most == 0 -> "Nobody has a point yet"
        leaders.size == 1 -> "${leaders.single()} leads with $most"
        leaders.size == 2 -> "${leaders[0]} and ${leaders[1]} lead with $most"
        else -> "${leaders.size} players lead with $most"
    }
}
