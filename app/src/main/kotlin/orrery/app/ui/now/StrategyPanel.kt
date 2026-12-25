package orrery.app.ui.now

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.Hold
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.holdsName
import orrery.app.ui.design.rememberTick
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.Objective
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.picksGivenAway
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.giveZeroToken
import orrery.game.round.pick
import orrery.game.round.pickTakers
import orrery.game.round.pickingSeat
import orrery.game.round.picksToCome
import orrery.game.round.speaker
import orrery.game.round.startActionPhase
import orrery.game.round.zeroToken
import orrery.game.score.publicsToTurnUp
import orrery.game.score.reveal as turnFaceUp
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/** One tap per pick; the picker moves on by itself. After the last pick it shows the turn order that came of it. */
@Composable
internal fun StrategyPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    reveal: @Composable (onPick: (Objective) -> Unit, onClose: () -> Unit) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    beside: Boolean,
    busy: Boolean,
) {
    val setup = @Composable { SetupObjectives(state, onAct, reveal) }
    val picker = state.pickingSeat()?.let(state::seat)
    if (picker != null) {
        Picking(state, picker, onAct, setup, busy)
    } else {
        Picked(state, onAct, onPlayer, setup, beside, busy)
    }
}

/**
 * The objectives that lie face up from setup, asked for in round 1 until they are in: scoring needs them. Quiet, as the
 * table can as well do it later.
 */
@Composable
private fun SetupObjectives(
    state: GameState,
    onAct: (Command) -> Unit,
    reveal: @Composable (onPick: (Objective) -> Unit, onClose: () -> Unit) -> Unit,
) {
    // The number of cards face up when the search was asked for, which says which reveal it is.
    var revealing by rememberSaveable { mutableStateOf<Int?>(null) }
    val missing = state.publicsToTurnUp()
    if (state.round.number != 1 || missing == 0 || LocalReadOnly.current) return
    Section(null) {
        ListRow(
            if (missing == 1) "Turn up 1 objective" else "Turn up $missing objectives",
            { revealing = state.score.revealed.size },
            support = "Face up from setup, not entered yet",
            trailing = { Chevron() },
        )
    }
    revealing?.let { faceUp ->
        reveal(
            { card ->
                revealing = null
                onAct { turnFaceUp(card.id, faceUp) }
            },
            { revealing = null },
        )
    }
}

@Composable
private fun Picking(
    state: GameState,
    picker: Seat,
    onAct: (Command) -> Unit,
    setup: @Composable () -> Unit,
    busy: Boolean,
) {
    ActionPane(dock = null, hint = state.pickHint(picker), busy = busy) {
        val tick = rememberTick()
        val then = state.picksToCome().drop(1).joinToString { state.nameOf(it) }
        val follows = if (then.isEmpty()) "last pick" else "then $then"
        val order = "Speaker: ${state.nameOf(state.speaker())} · $follows"
        // Where height is short the cards come first, and the order of the picks after them.
        val short = shortOfHeight()
        StageHead(picker.doing("picks"), support = order.takeUnless { short }, next = null)
        var reading by rememberSaveable { mutableStateOf<String?>(null) }
        // The card whose taker is asked for: only where picks are given away.
        var giving by remember(state) { mutableStateOf<StrategyCard?>(null) }
        val takers = state.pickTakers()
        Section("Strategy cards".takeUnless { LocalLow.current }) {
            Padded {
                BoxWithConstraints {
                    val cards = state.setup.ruleset.strategyCards()
                    // Four where there is width for them: two lines of cards leave room for the name and the clock.
                    val across = listOf(4, 2).firstOrNull { cardsFit(cards, it, constraints.maxWidth) } ?: 1
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cards.chunked(across).forEach { line ->
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                                line.forEach { card ->
                                    val take = unlessReadOnly {
                                        val taker = takers.singleOrNull()
                                        if (taker == null) {
                                            giving = card
                                        } else {
                                            tick()
                                            onAct { pick(card.id, picker.id, taker) }
                                        }
                                    }
                                    CardChoice(state, card, Modifier.weight(1f), take) { reading = card.id.value }
                                }
                            }
                        }
                    }
                }
            }
        }
        state.setup.ruleset.strategyCards().find { it.id.value == reading }?.let {
            StrategyCardSheet(it) { reading = null }
        }
        giving?.let { card ->
            Sheet("${card.name} for whom?", { giving = null }) {
                SeatChips(
                    takers.mapNotNull(state::seat),
                    { taker ->
                        tick()
                        giving = null
                        onAct { pick(card.id, picker.id, taker.id) }
                    },
                )
            }
        }
        if (short) Text(order, style = MaterialTheme.typography.bodyLarge)
        setup()
        if (!LocalReadOnly.current) {
            Section("Skip ahead") {
                ListRow("Start action phase", { onAct { startActionPhase() } }, trailing = { Chevron() })
            }
        }
    }
}

/** Whether [across] tiles side by side have every card's name in words that need shrinking by a quarter at most. */
@Composable
private fun cardsFit(cards: List<StrategyCard>, across: Int, width: Int): Boolean {
    val type = MaterialTheme.typography
    val least = type.titleMedium.copy(fontSize = type.titleMedium.fontSize * 0.75f)
    val measurer = rememberTextMeasurer()
    val number = measurer.measure("8", type.headlineMedium).size.width
    // The gaps between the tiles, then a tile's sides and the gap after its number.
    val room = with(LocalDensity.current) {
        (width - 8.dp.roundToPx() * (across - 1)) / across - number - 36.dp.roundToPx()
    }
    return cards.all { measurer.holdsName(it.name, least, room) }
}

private fun GameState.pickHint(picker: Seat) = if (picksGivenAway()) {
    "Checks and Balances: ${picker.name} picks for another"
} else {
    "${picker.name} picks a strategy card"
}

/** A strategy card with who took it, or with the trade goods that come with taking it. */
@Composable
private fun CardChoice(
    state: GameState,
    card: StrategyCard,
    modifier: Modifier,
    onPick: (() -> Unit)?,
    onRead: () -> Unit,
) {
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
        onHold = Hold("Read the card", onRead),
    )
}

@Composable
private fun Picked(
    state: GameState,
    onAct: (Command) -> Unit,
    onPlayer: ((SeatId) -> Unit)?,
    setup: @Composable () -> Unit,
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
    setup()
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
