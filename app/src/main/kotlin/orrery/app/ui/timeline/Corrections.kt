package orrery.app.ui.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.label
import orrery.app.ui.design.touchTarget
import orrery.catalog.StrategyCard
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.returnToRound
import orrery.game.log.setActiveSeat
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.giveCard
import orrery.game.round.giveSpeaker
import orrery.game.round.putCardBack
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.round.swapCards
import orrery.game.score.adjustPoints
import orrery.game.score.isOver
import orrery.game.score.points
import orrery.game.setup.isPlaying
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.count

/** Puts right what was recorded wrong. Every tap is its own act, so Undo takes it back. */
@Composable
fun Corrections(state: GameState, onAct: (Command) -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Points(state, onAct)
        Speaker(state, onAct)
        Turns(state, onAct)
        Cards(state, onAct)
        Counters(state, onAct)
    }
}

@Composable
private fun Points(state: GameState, onAct: (Command) -> Unit) {
    Heading("Victory points")
    state.setup.seats.forEach { seat ->
        val points = state.points(seat.id)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            SeatGlyph(seat.color)
            Stepper(
                "${seat.name} VP",
                points,
                { onAct { adjustPoints(seat.id, it - points) } },
                0..state.setup.ruleset.config.vpTarget,
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Speaker(state: GameState, onAct: (Command) -> Unit) {
    val speaker = state.speaker()
    Heading("Speaker: ${state.nameOf(speaker)}")
    if (state.isOver()) {
        Note("The game is over, so the speaker stays.")
        return
    }
    if (state.speakerOwed()) Note("A choice here also counts for the strategy card being played.")
    Seats(state) { seat ->
        SeatChoice(
            seat,
            state.label(seat),
            "Speaker ${seat.name}",
            seat.id == speaker,
            enabled = state.isPlaying(seat.id),
        ) {
            onAct { giveSpeaker(seat.id) }
        }
    }
}

@Composable
private fun Turns(state: GameState, onAct: (Command) -> Unit) {
    val active = state.activeSeat()
    Heading(active?.let { "Turn: ${state.nameOf(it)}" } ?: "Turn and passing")
    if (state.isOver()) {
        Note("The game is over, so nobody has a turn.")
        return
    }
    if (state.round.phase != Phase.Action) {
        BackIn(state, onAct)
        return
    }
    if (state.round.strategicAction != null) Note("Moving the turn closes the open secondaries.")
    Seats(state) { seat ->
        SeatChoice(
            seat,
            state.label(seat),
            "Turn to ${seat.name}",
            seat.id == active,
            enabled = state.isPlaying(seat.id) && seat.id !in state.round.passed,
            mark = MaterialTheme.colorScheme.primary,
        ) {
            onAct { setActiveSeat(seat.id) }
        }
    }
    Text("Passed", style = MaterialTheme.typography.titleMedium)
    Seats(state) { seat ->
        val passed = seat.id in state.round.passed
        SeatChoice(
            seat,
            if (passed && state.isPlaying(seat.id)) "${seat.name} · passed" else state.label(seat),
            if (passed) "${seat.name} back in" else "${seat.name} passed",
            passed,
            enabled = state.isPlaying(seat.id),
        ) {
            onAct { setPassed(seat.id, !passed) }
        }
    }
}

/** Outside the action phase there is one thing to do here, and only right after the last pass. */
@Composable
private fun BackIn(state: GameState, onAct: (Command) -> Unit) {
    val seats = state.setup.seats.filter { state.returnToRound(it.id).isNotEmpty() }
    if (seats.isEmpty()) {
        Note("Turns and passing can be corrected in the action phase only.")
        return
    }
    Note("Everyone has passed. A seat put back in plays on alone.")
    Choices {
        seats.forEach { seat ->
            SeatChoice(seat, "${seat.name} back in", "${seat.name} back in", false) {
                onAct { returnToRound(seat.id) }
            }
        }
    }
}

/** A wrong pick put right, and cards that change hands in the middle of a round. */
@Composable
private fun Cards(state: GameState, onAct: (Command) -> Unit) {
    Heading("Strategy cards")
    if (state.isOver()) {
        Note("The game is over, so the cards stay.")
        return
    }
    if (state.round.phase == Phase.Agenda) {
        Note("Nobody holds a strategy card in the agenda phase.")
        return
    }
    if (state.round.turnsEnded > 0 || state.round.playedThisTurn) {
        Note("Whoever has the turn keeps it.")
    }
    val cards = state.setup.ruleset.strategyCards()
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    fun holder(card: StrategyCard) = state.round.picks[card.id]?.let(state::seat)

    Choices {
        cards.forEach { card ->
            val seat = holder(card)
            SeatChoice(
                seat,
                listOfNotNull("${card.initiative} ${card.name}", seat?.name).joinToString(" · "),
                "Card ${card.name}",
                card.id.value == chosen,
            ) { chosen = card.id.value }
        }
    }
    val card = cards.find { it.id.value == chosen }
    if (card == null) {
        Note("Choose a card to move it.")
        return
    }
    val held = holder(card)
    Text("${card.name} to", style = MaterialTheme.typography.titleMedium)
    Seats(state) { seat ->
        SeatChoice(
            seat,
            state.label(seat),
            "${card.name} to ${seat.name}",
            seat.id == held?.id,
            enabled = state.isPlaying(seat.id),
        ) {
            onAct { giveCard(card.id, seat.id) }
        }
    }
    if (held == null) return
    // An eliminated seat takes no card, so it has nothing to swap either.
    val others = cards.mapNotNull { other ->
        holder(other)?.takeIf { it.id != held.id && state.isPlaying(held.id) && state.isPlaying(it.id) }
            ?.let { other to it }
    }
    if (others.isNotEmpty()) {
        Text("Swap ${card.name} with", style = MaterialTheme.typography.titleMedium)
        Choices {
            others.forEach { (other, seat) ->
                SeatChoice(seat, "${other.name} · ${seat.name}", "Swap ${card.name} with ${other.name}", false) {
                    onAct { swapCards(card.id, other.id) }
                }
            }
        }
    }
    QuietButton("Put ${card.name} back", { onAct { putCardBack(card.id) } })
}

@Composable
private fun Counters(state: GameState, onAct: (Command) -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val owner = state.setup.seats.getOrNull(chosen) ?: state.setup.seats.firstOrNull() ?: return
    Heading("Counters of ${owner.name}")
    Seats(state) { seat ->
        SeatChoice(seat, seat.name, "Counters of ${seat.name}", seat.id == owner.id) { chosen = seat.id.index }
    }

    @Composable
    fun counter(label: String, counter: Counter) {
        val value = state.count(owner.id, counter)
        Stepper(
            label,
            value,
            { onAct { adjustCounter(owner.id, counter, it - value) } },
            0..Int.MAX_VALUE,
            Modifier.fillMaxWidth(),
        )
    }

    counter("Trade goods", Counter.TradeGoods)
    counter("Commodities", Counter.Commodities)
    counter("Tactic", Counter.Tactic)
    counter("Fleet", Counter.Fleet)
    counter("Strategy", Counter.Strategy)
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Seats(state: GameState, choice: @Composable (Seat) -> Unit) = Choices {
    state.setup.seats.forEach { choice(it) }
}

@Composable
private fun Choices(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}

/** Something to tap: the glyph of [seat], if it is anyone's, and [label]; a heavy frame in [mark] shows the one that is [chosen]. */
@Composable
private fun SeatChoice(
    seat: Seat?,
    label: String,
    description: String,
    chosen: Boolean,
    enabled: Boolean = true,
    mark: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick,
        Modifier.heightIn(min = touchTarget()).semantics {
            contentDescription = description
            selected = chosen
        },
        enabled = enabled,
        border = if (chosen) BorderStroke(4.dp, mark) else ButtonDefaults.outlinedButtonBorder(enabled),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        if (seat != null) {
            SeatGlyph(seat.color, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            Modifier.widthIn(max = 200.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
