package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.InitiativeRing
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.ScrollingPane
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.endTurn
import orrery.game.round.initiativeOrder
import orrery.game.round.nextRound
import orrery.game.round.nextSeat
import orrery.game.round.pass
import orrery.game.score.isOver
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** The panel of the current phase. [agenda] is the agenda phase's; [score] stands beside it where there is room. */
@Composable
fun NowScreen(
    state: GameState,
    onAct: (Command) -> Unit,
    agenda: @Composable () -> Unit,
    score: (@Composable () -> Unit)? = null,
) {
    Row {
        Box(Modifier.weight(1f)) {
            if (state.round.phase == Phase.Agenda && !state.isOver()) agenda() else ActionPanel(state, onAct)
        }
        if (score != null) Box(Modifier.weight(1f)) { score() }
    }
}

@Composable
private fun ActionPanel(state: GameState, onAct: (Command) -> Unit) = ScrollingPane { expanded ->
    val active = state.activeSeat()
    val next = state.nextSeat()
    val winner = state.score.winner
    val type = MaterialTheme.typography
    val turn: @Composable ColumnScope.() -> Unit = {
        Text("Round ${state.round.number}", style = if (expanded) type.displayMedium else type.titleLarge)
        Text(
            when {
                winner != null -> "${state.nameOf(winner)} has won"
                active == null -> "Everyone has passed"
                else -> state.nameOf(active)
            },
            style = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 76.sp) else type.displayMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (next != null) {
            Text("Next: ${state.nameOf(next)}", style = if (expanded) type.headlineLarge else type.titleLarge)
        }
    }
    val ring = @Composable { size: Dp ->
        InitiativeRing(
            order = state.initiativeOrder().mapNotNull(state::seat),
            active = active,
            next = next,
            passed = state.round.passed,
            modifier = Modifier.size(size),
        )
    }
    if (expanded) {
        ring(280.dp)
        turn()
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), content = turn)
            ring(128.dp)
        }
    }
    if (winner != null) return@ScrollingPane
    if (active == null) {
        PrimaryButton("Next round", { onAct { nextRound() } }, Modifier.fillMaxWidth())
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PrimaryButton("End turn", { onAct { endTurn(active) } }, Modifier.weight(2f))
            QuietButton("Pass", { onAct { pass(active) } }, Modifier.weight(1f))
        }
    }
}
