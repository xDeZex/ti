package orrery.app.ui.now

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.rememberTick
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.picksGivenAway
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.giveZeroToken
import orrery.game.round.pick
import orrery.game.round.pickingSeat
import orrery.game.round.picksToCome
import orrery.game.round.speaker
import orrery.game.round.startActionPhase
import orrery.game.round.zeroToken
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** One tap per pick; the picker moves on by itself. After the last pick it shows the turn order that came of it. */
@Composable
internal fun StrategyPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) {
    val picker = state.pickingSeat()?.let(state::seat)
    if (picker != null) Picking(state, picker, onAct, busy) else Picked(state, onAct, onPlayer, beside, busy)
}

@Composable
private fun Picking(state: GameState, picker: Seat, onAct: (Command) -> Unit, busy: Boolean) =
    ActionPane(dock = null, hint = state.pickHint(picker), busy = busy) {
        val tick = rememberTick()
        val then = state.picksToCome().drop(1).joinToString { state.nameOf(it) }
        val follows = if (then.isEmpty()) "last pick" else "then $then"
        StageHead(
            picker.doing("picks"),
            support = "Speaker: ${state.nameOf(state.speaker())} · $follows",
            next = null,
        )
        Section("Strategy cards") {
            Padded {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.setup.ruleset.strategyCards().chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                            pair.forEach { card ->
                                val take = unlessReadOnly {
                                    tick()
                                    onAct { pick(card.id, picker.id) }
                                }
                                CardChoice(state, card, Modifier.weight(1f), take)
                            }
                        }
                    }
                }
            }
        }
        if (!LocalReadOnly.current) {
            Section("Leave early") {
                ListRow("Start action phase", { onAct { startActionPhase() } }, trailing = { Chevron() })
            }
        }
    }

private fun GameState.pickHint(picker: Seat) = if (picksGivenAway()) {
    "Checks and Balances: ${picker.name} picks for another; swap the cards after the last pick"
} else {
    "${picker.name} picks a strategy card"
}

/** A strategy card with who took it, or with the trade goods that come with taking it. */
@Composable
private fun CardChoice(state: GameState, card: StrategyCard, modifier: Modifier, onPick: (() -> Unit)?) {
    val holder = state.round.picks[card.id]?.let(state::seat)
    val goods = state.round.tradeGoods[card.id] ?: 0
    val spoken = listOfNotNull(
        "${card.initiative} ${card.name}",
        holder?.let { "taken by ${it.name}" },
        "$goods trade goods".takeIf { goods > 0 },
    ).joinToString()
    ChoiceTile(
        card.name,
        onPick,
        modifier,
        number = card.initiative,
        support = "+$goods TG".takeIf { goods > 0 },
        seat = holder,
        enabled = holder == null,
        description = spoken,
    )
}

@Composable
private fun Picked(
    state: GameState,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) = ActionPane(
    dock = {
        Acts(null) { PrimaryButton("Start action phase", { onAct { startActionPhase() } }, Modifier.fillMaxWidth()) }
    },
    busy = busy,
) {
    StageTitle("Turn order")
    // The stage is their title already.
    if (!beside) SeatOrder(state, onPlayer, title = null)
    var moving by remember(state) { mutableStateOf(false) }
    val left = state.setup.ruleset.strategyCards().filter { it.id !in state.round.picks }
    if (left.isNotEmpty() || !moving) {
        Section("Before the first turn") {
            if (left.isNotEmpty()) {
                ListRow("1 trade good on each card left", onClick = null, support = left.joinToString { it.name })
            }
            if (!moving) {
                val holder = state.zeroToken()?.let(state::nameOf) ?: "nobody"
                val move = unlessReadOnly { moving = true }
                ListRow("0 token: $holder", move, trailing = move?.let { { Chevron() } })
            }
        }
    }
    if (moving) {
        BackHandler { moving = false }
        Section("Who has the 0 token?") {
            Padded {
                val others = state.seatsPlaying().filter { it.id != state.zeroToken() }
                val from = state.zeroToken()
                SeatChips(others, { seat -> onAct { giveZeroToken(seat.id, from) } })
            }
            if (state.round.zeroToken != null) {
                val from = state.zeroToken()
                ListRow("Put it back", { onAct { giveZeroToken(null, from) } })
            }
        }
    }
}
