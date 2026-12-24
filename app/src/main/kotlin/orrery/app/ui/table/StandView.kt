package orrery.app.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.RunningTimer
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatTile
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rememberHandover
import orrery.game.Seat
import orrery.game.clock.seatTime
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.nextSeat
import orrery.game.round.playableCards
import orrery.game.round.seatsInOrder
import orrery.game.round.turnId
import orrery.game.score.points
import orrery.game.setup.isEliminated
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** One reading direction, for a screen that stands: the active seat as large as it fits, and everyone's points. */
@Composable
internal fun StandView(state: GameState, now: Long, timer: RunningTimer?, onAct: (Command) -> Unit) {
    val active = state.activeSeat()?.let(state::seat) ?: return
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(3f).fillMaxHeight()) {
                    Turn(state, active, now, timer, Modifier.weight(1f))
                    TurnButtons(state, active, onAct)
                }
                Seats(state, now, timer, Modifier.weight(2f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
                Turn(state, active, now, timer, upright = true)
                Seats(state, now, timer, Modifier.weight(1f))
                TurnButtons(state, active, onAct)
            }
        }
    }
}

/**
 * The name, and under it who is next and what the active seat has. An [upright] phone has no height to spare if eight
 * seats are to stay in sight: there who is next takes the place of the round, which stands in the bar just above. With a
 * [timer] its countdown is the largest thing after the name; on a phone the points are then in the list alone.
 */
@Composable
private fun Turn(
    state: GameState,
    active: Seat,
    now: Long,
    timer: RunningTimer?,
    modifier: Modifier = Modifier,
    upright: Boolean = false,
) {
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    val tight = upright && !expanded
    val glance = if (expanded) type.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp) else type.displaySmall
    Column(modifier) {
        Box(Modifier.weight(1f, fill = false)) {
            val least = if (expanded) 72.sp else 40.sp
            val most = if (expanded) {
                220.sp
            } else if (tight) {
                if (timer == null) 72.sp else 56.sp
            } else {
                96.sp
            }
            rememberHandover(active).content { Name(it, least, most) }
        }
        if (timer != null) {
            val size = if (expanded) {
                144.dp
            } else if (tight) {
                64.dp
            } else {
                72.dp
            }
            TurnClock(timer, size) { Next(state) }
            if (!expanded) return@Column
        } else if (!tight) {
            Next(state)
        }
        val apart = if (tight) Arrangement.spacedBy(24.dp) else Arrangement.SpaceBetween
        Row(Modifier.fillMaxWidth(), apart, Alignment.CenterVertically) {
            // A phone has no width for how far there is to go.
            val of = if (expanded) " of ${state.setup.ruleset.config.vpTarget}" else ""
            Text("${state.points(active.id)}$of VP", style = glance)
            if (timer == null) Text(spell(state.seatTime(active.id, now)), style = glance)
            if (tight) Next(state, Modifier.weight(1f)) else Text("Round ${state.round.number}", style = glance)
        }
    }
}

@Composable
internal fun Next(state: GameState, modifier: Modifier = Modifier) = Text(
    state.nextSeat()?.let { "Next: ${state.nameOf(it)}" } ?: "Last player",
    modifier,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.run { if (LocalExpanded.current) headlineMedium else titleLarge },
)

/** As large as it fits between [least] and [most]. */
@Composable
private fun Name(seat: Seat, least: TextUnit, most: TextUnit) {
    val expanded = LocalExpanded.current
    BoxWithConstraints {
        // A line is a fifth taller than its font size; a size that fills the height loses the tail of a g.
        val height = with(LocalDensity.current) { (maxHeight / 1.2f).toSp() }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SeatGlyph(seat.color, Modifier.size(if (expanded) 96.dp else 56.dp))
            Text(
                seat.name,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.primary,
                autoSize = TextAutoSize.StepBased(least, height.value.coerceIn(least.value, most.value).sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.displayLarge.copy(lineHeight = 1.em),
            )
        }
    }
}

@Composable
private fun Seats(state: GameState, now: Long, timer: RunningTimer?, modifier: Modifier) {
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    val scroll = rememberScrollState()
    val activeRow = remember { BringIntoViewRequester() }
    // Also when the list gets another height, as when the phone is turned.
    LaunchedEffect(state.activeSeat(), scroll.viewportSize, scroll.maxValue) { activeRow.bringIntoView() }
    Column(modifier.verticalScroll(scroll), Arrangement.spacedBy(if (expanded) 4.dp else 2.dp)) {
        state.seatsInOrder().forEach { seat ->
            val out = state.isEliminated(seat.id)
            val active = seat.id == state.activeSeat()
            SeatTile(
                seat,
                active,
                passed = seat.id in state.round.passed,
                Modifier.fillMaxWidth().then(if (active) Modifier.bringIntoViewRequester(activeRow) else Modifier),
                out = out,
            ) {
                if (!out) {
                    Text(
                        timeOf(state, seat.id, now, timer),
                        style = if (expanded) type.headlineSmall else type.titleMedium,
                    )
                }
                Text("${state.points(seat.id)}", style = if (expanded) type.displayMedium else type.headlineMedium)
            }
        }
    }
}

/** The dock: what can be played, and the turn's end. In a low window all of it on one line. */
@Composable
private fun TurnButtons(state: GameState, active: Seat, onAct: (Command) -> Unit) {
    if (LocalReadOnly.current) return
    val dock = Modifier.grouped().background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium)
    val gap = Arrangement.spacedBy(8.dp)
    val type = MaterialTheme.typography
    val cards = state.playableCards(active.id)
    val turn = state.turnId()
    if (LocalLow.current) {
        Row(dock.fillMaxWidth().padding(8.dp), gap, Alignment.CenterVertically) {
            // On one line a card's name needs the width, and beside a second card its number gives way too.
            Plays(cards, active.id, onAct, numbers = cards.size == 1, share = 2f)
            TurnEnd(active, turn, onAct, Modifier, type.titleLarge)
        }
    } else {
        Column(dock.fillMaxWidth().padding(8.dp), gap) {
            if (cards.isNotEmpty()) Row(horizontalArrangement = gap) { Plays(cards, active.id, onAct) }
            Row(horizontalArrangement = gap) {
                val tall = Modifier.height(if (LocalExpanded.current) 96.dp else 64.dp)
                TurnEnd(active, turn, onAct, tall, type.headlineMedium)
            }
        }
    }
}
