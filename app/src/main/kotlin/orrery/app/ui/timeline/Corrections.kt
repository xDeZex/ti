package orrery.app.ui.timeline

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ChoiceTile
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.grouped
import orrery.app.ui.design.tilesPerRow
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.returnToRound
import orrery.game.log.setActiveSeat
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.giveCard
import orrery.game.round.giveSpeaker
import orrery.game.round.giveZeroToken
import orrery.game.round.putCardBack
import orrery.game.round.replaceCard
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.round.swapCards
import orrery.game.round.turnId
import orrery.game.round.turnsBegun
import orrery.game.round.unplay
import orrery.game.round.zeroToken
import orrery.game.score.adjustPoints
import orrery.game.score.isOver
import orrery.game.score.points
import orrery.game.setup.isPlaying
import orrery.game.setup.seat
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.count

private enum class Form(val title: String) {
    Points("Points"),
    Speaker("Speaker"),
    ZeroToken("0 token"),
    Turns("Turn and passing"),
    Cards("Strategy cards"),
    Counters("Counters"),
}

/**
 * Puts right what was recorded wrong: a row per kind of thing, each opening its own form. Every tap in a form is its
 * own act, so Undo takes it back.
 */
@Composable
fun Corrections(state: GameState, onAct: (Command) -> Unit) {
    var form by rememberSaveable { mutableStateOf<Form?>(null) }
    BackHandler(enabled = form != null) { form = null }
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
        val open = form
        if (open == null) {
            Section(null) {
                Form.entries.forEach { ListRow(it.title, { form = it }, trailing = { Chevron() }) }
            }
            Note(
                "Objectives are ticked and unticked on Score; technologies and planets are on Players, laws and their votes on Laws.",
            )
            return@Column
        }
        FormHead(if (open == Form.Cards) "${open.title}, round ${state.round.number}" else open.title) { form = null }
        when (open) {
            Form.Points -> Points(state, onAct)
            Form.Speaker -> Speaker(state, onAct)
            Form.ZeroToken -> ZeroToken(state, onAct)
            Form.Turns -> Turns(state, onAct)
            Form.Cards -> Cards(state, onAct)
            Form.Counters -> Counters(state, onAct)
        }
    }
}

/** A cross leads back to the rows, as in a sheet: the arrow is the top bar's, which leaves the whole screen. */
@Composable
private fun FormHead(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().grouped(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        IconAction(OrreryIcons.Close, "Close", onClose)
    }
}

@Composable
private fun Points(state: GameState, onAct: (Command) -> Unit) {
    Note("A wrongly ticked objective is unticked on Score, so that it is no longer marked as scored.")
    Note(
        "The buttons here change the total only. To move a point with its reason, such as Custodians, go to Score, " +
            "tap the player and use ⋮ on the point.",
    )
    PointSteppers(state, onAct)
}

@Composable
private fun PointSteppers(state: GameState, onAct: (Command) -> Unit) = Section(null) {
    state.setup.seats.forEach { seat ->
        val points = state.points(seat.id)
        Padded {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                SeatGlyph(seat.color)
                Stepper(
                    seat.name,
                    points,
                    { onAct { adjustPoints(seat.id, it - points) } },
                    0..state.setup.ruleset.config.vpTarget,
                    Modifier.weight(1f),
                    name = "${seat.name} VP",
                )
            }
        }
    }
}

@Composable
private fun Speaker(state: GameState, onAct: (Command) -> Unit) {
    if (state.isOver()) {
        Note("The game is over, so the speaker stays.")
        return
    }
    if (state.speakerOwed()) Note("A choice here also counts for the strategy card being played.")
    Seats(
        null,
        state,
        chosen = setOf(state.speaker()),
        enabled = { state.isPlaying(it.id) },
        hint = { state.outOfGame(it) },
        description = { "Speaker ${it.name}" },
    ) {
        val from = state.speaker()
        onAct { giveSpeaker(it.id, from) }
    }
}

@Composable
private fun ZeroToken(state: GameState, onAct: (Command) -> Unit) {
    if (state.isOver()) {
        Note("The game is over, so the token stays.")
        return
    }
    if (state.turnsBegun()) Note("Whoever has the turn keeps it.")
    Seats(
        null,
        state,
        chosen = setOfNotNull(state.zeroToken()),
        enabled = { state.isPlaying(it.id) },
        hint = { state.outOfGame(it) },
        description = { "0 token to ${it.name}" },
    ) {
        val from = state.zeroToken()
        onAct { giveZeroToken(it.id, from) }
    }
    if (state.round.zeroToken != null) {
        val from = state.zeroToken()
        Section(null) { ListRow("Put the 0 token back", { onAct { giveZeroToken(null, from) } }) }
    }
}

@Composable
private fun Turns(state: GameState, onAct: (Command) -> Unit) {
    if (state.isOver()) {
        Note("The game is over, so nobody has a turn.")
        return
    }
    if (state.round.phase != Phase.Action) {
        BackIn(state, onAct)
        return
    }
    if (state.round.strategicAction != null) Note("Moving the turn closes the open secondaries.")
    Seats(
        "Turn",
        state,
        chosen = setOfNotNull(state.activeSeat()),
        enabled = { state.isPlaying(it.id) && it.id !in state.round.passed },
        hint = { state.outOfGame(it) },
        description = { "Turn to ${it.name}" },
    ) {
        val from = state.activeSeat()
        val turn = state.turnId()
        onAct { setActiveSeat(it.id, from, turn) }
    }
    Seats(
        "Passed",
        state,
        chosen = state.round.passed,
        enabled = { state.isPlaying(it.id) },
        hint = { state.outOfGame(it) ?: "passed".takeIf { _ -> it.id in state.round.passed } },
        description = { if (it.id in state.round.passed) "${it.name} back in" else "${it.name} passed" },
    ) { seat -> onAct { setPassed(seat.id, seat.id !in state.round.passed) } }
}

/** Outside the action phase there is one thing to do here, and only right after the last pass. */
@Composable
private fun BackIn(state: GameState, onAct: (Command) -> Unit) {
    val seats = state.setup.seats.filter { state.returnToRound(it.id).isNotEmpty() }
    if (seats.isEmpty()) {
        val done = state.round.stepsDone.isNotEmpty() ||
            state.score.grants.any { it.round == state.round.number && it.phase == Phase.Status }
        Note(
            if (state.round.phase == Phase.Status && done) {
                "To put a seat back in, first undo what was ticked off or scored in this status phase."
            } else {
                "Turns and passing can be corrected in the action phase only."
            },
        )
        return
    }
    Note("Everyone has passed. A seat put back in plays on alone.")
    Section("Back in") {
        Padded {
            SeatChips(seats, { onAct { returnToRound(it.id) } }, description = { "${it.name} back in" })
        }
    }
}

/** A wrong pick put right, and cards that change hands in the middle of a round. */
@Composable
private fun Cards(state: GameState, onAct: (Command) -> Unit) {
    if (state.isOver()) {
        Note("The game is over, so the cards stay.")
        return
    }
    if (state.round.phase == Phase.Agenda) {
        Note("Nobody holds a strategy card in the agenda phase.")
        return
    }
    Note("Earlier rounds stay as recorded.")
    if (state.turnsBegun()) {
        Note("Whoever has the turn keeps it.")
    }
    val cards = state.setup.ruleset.strategyCards()
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    fun holder(card: StrategyCard) = state.round.picks[card.id]?.let(state::seat)

    Section("Card") {
        Tiles(cards) { card, modifier ->
            ChoiceTile(
                card.name,
                { chosen = card.id.value },
                modifier,
                number = card.initiative,
                seat = holder(card),
                support = "used".takeIf { card.id in state.round.played },
                selected = card.id.value == chosen,
                description = "Card ${card.name}",
            )
        }
    }
    val card = cards.find { it.id.value == chosen }
    if (card == null) {
        Note("Choose a card to move it.")
        return
    }
    val held = holder(card)
    if (card.id in state.round.played) {
        Section(null) { ListRow("Mark ${card.name} unused", { onAct { unplay(card.id) } }) }
    }
    Seats(
        "${card.name} to",
        state,
        chosen = setOfNotNull(held?.id),
        enabled = { state.isPlaying(it.id) },
        hint = { state.outOfGame(it) },
        description = { "${card.name} to ${it.name}" },
    ) { onAct { giveCard(card.id, it.id, from = held?.id) } }
    if (held == null) {
        InPlaceOf(state, card, cards, onAct)
        return
    }
    // An eliminated seat takes no card, so it has nothing to swap either.
    val others = cards.mapNotNull { other ->
        holder(other)?.takeIf { it.id != held.id && state.isPlaying(held.id) && state.isPlaying(it.id) }
            ?.let { other to it }
    }
    if (others.isNotEmpty()) {
        Section("Swap ${card.name} with") {
            Tiles(others) { (other, seat), modifier ->
                ChoiceTile(
                    other.name,
                    { onAct { swapCards(card.id, other.id, from = held.id, with = seat.id) } },
                    modifier,
                    number = other.initiative,
                    seat = seat,
                    description = "Swap ${card.name} with ${other.name}",
                )
            }
        }
    }
    Section(null) { ListRow("Put ${card.name} back", { onAct { putCardBack(card.id, from = held.id) } }) }
}

/** [card], which nobody holds, for a card picked by mistake, which goes back. */
@Composable
private fun InPlaceOf(state: GameState, card: StrategyCard, cards: List<StrategyCard>, onAct: (Command) -> Unit) {
    val held = cards.mapNotNull { other ->
        state.round.picks[other.id]?.takeIf(state::isPlaying)?.let(state::seat)?.let { other to it }
    }
    if (held.isEmpty()) return
    Section("Or give ${card.name} in place of") {
        Tiles(held) { (wrong, seat), modifier ->
            ChoiceTile(
                wrong.name,
                { onAct { replaceCard(wrong.id, card.id, from = seat.id) } },
                modifier,
                number = wrong.initiative,
                seat = seat,
                description = "${card.name} in place of ${wrong.name}",
            )
        }
    }
}

@Composable
private fun Counters(state: GameState, onAct: (Command) -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val owner = state.setup.seats.getOrNull(chosen) ?: state.setup.seats.firstOrNull() ?: return
    Seats(
        "Player",
        state,
        chosen = setOf(owner.id),
        description = { "Counters of ${it.name}" },
    ) { chosen = it.id.index }

    @Composable
    fun counter(label: String, counter: Counter) {
        val value = state.count(owner.id, counter)
        Stepper(label, value, { onAct { adjustCounter(owner.id, counter, it - value) } }, 0..Int.MAX_VALUE)
    }

    Section(null) {
        counter("Trade goods", Counter.TradeGoods)
        counter("Commodities", Counter.Commodities)
        counter("Tactic", Counter.Tactic)
        counter("Fleet", Counter.Fleet)
        counter("Strategy", Counter.Strategy)
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

private fun GameState.outOfGame(seat: Seat): String? = "eliminated".takeUnless { isPlaying(seat.id) }

/** The players of the game to choose from, in a group of their own. */
@Composable
private fun Seats(
    title: String?,
    state: GameState,
    chosen: Set<SeatId>,
    enabled: (Seat) -> Boolean = { true },
    hint: (Seat) -> String? = { null },
    description: (Seat) -> String,
    onChoose: (Seat) -> Unit,
) = Section(title) {
    Padded {
        SeatChips(
            state.setup.seats,
            onChoose,
            chosen = chosen,
            enabled = enabled,
            hint = hint,
            description = description,
        )
    }
}

/** Strategy cards, side by side as on the board of the strategy phase. */
@Composable
private fun <T> Tiles(items: List<T>, tile: @Composable (T, Modifier) -> Unit) = Padded {
    val columns = tilesPerRow()
    items.chunked(columns).forEach { line ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            line.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
            if (line.size < columns) Spacer(Modifier.weight(1f))
        }
    }
}
