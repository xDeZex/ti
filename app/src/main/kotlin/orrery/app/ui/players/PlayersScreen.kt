package orrery.app.ui.players

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.Section
import orrery.app.ui.design.grouped
import orrery.app.ui.design.touchTarget
import orrery.catalog.FactionId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.setup.isEliminated
import orrery.game.sheet.Counter
import orrery.game.sheet.count
import orrery.game.sheet.faction
import orrery.game.sheet.ownedTechs
import orrery.game.sheet.planetValues
import orrery.game.sheet.planetsOf

/**
 * The seats and their sheets: one at a time on a narrow window; on a wide one the seats beside one sheet. [initial] is
 * the seat to open on, for whoever came here by tapping one. [onAbout] leads to what there is to read on the faction
 * of a seat.
 */
@Composable
fun PlayersScreen(
    state: GameState,
    onAct: (Command) -> Unit,
    initial: SeatId? = null,
    onAbout: (SeatId, FactionId) -> Unit = { _, _ -> },
) {
    if (LocalExpanded.current) {
        ListAndSheet(state, onAct, initial, onAbout)
    } else {
        ListThenSheet(state, onAct, initial, onAbout)
    }
}

@Composable
private fun ListThenSheet(
    state: GameState,
    onAct: (Command) -> Unit,
    initial: SeatId?,
    onAbout: (SeatId, FactionId) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initial?.index) }
    val seat = open?.let { state.setup.seats.getOrNull(it) }
    BackHandler(enabled = seat != null) { open = null }
    if (seat == null) {
        ScrollingPane {
            Section(null) {
                state.setup.seats.forEach { entry ->
                    SeatRow(
                        entry,
                        state.standing(entry),
                        support = state.holdings(entry),
                        onClick = { open = entry.id.index },
                        trailing = { Chevron() },
                    )
                }
            }
        }
    } else {
        key(seat.id) { SeatSheet(state, seat, onAct, onAbout) { open = null } }
    }
}

@Composable
private fun ListAndSheet(
    state: GameState,
    onAct: (Command) -> Unit,
    initial: SeatId?,
    onAbout: (SeatId, FactionId) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initial?.index ?: 0) }
    val seat = state.setup.seats.getOrNull(open) ?: return
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(2f).fillMaxHeight()) {
            ScrollingPane {
                Section(null) {
                    state.setup.seats.forEach { entry ->
                        val shown = entry.id == seat.id
                        // A SeatRow has no selected state of its own.
                        val mark = if (shown) Modifier.shownMark(MaterialTheme.colorScheme.onSurface) else Modifier
                        SeatRow(
                            entry,
                            state.standing(entry),
                            mark.semantics { selected = shown },
                            support = state.tradable(entry),
                            onClick = { open = entry.id.index },
                        )
                    }
                }
            }
        }
        Box(Modifier.weight(3f).fillMaxHeight()) { key(seat.id) { SeatSheet(state, seat, onAct, onAbout) } }
    }
}

/** The outline of the seat whose sheet is shown, inside the brass one that the active seat has on the same row. */
private fun Modifier.shownMark(color: Color): Modifier = drawWithContent {
    drawContent()
    val inset = 5.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius(8.dp.toPx()),
        style = Stroke(2.dp.toPx()),
    )
}

/** One seat's sheet under its glyph and name, which stay while it scrolls. */
@Composable
private fun SeatSheet(
    state: GameState,
    seat: Seat,
    onAct: (Command) -> Unit,
    onAbout: (SeatId, FactionId) -> Unit,
    onBack: (() -> Unit)? = null,
) = ScrollingPane(top = { SheetHead(state, seat, onBack) }) { expanded ->
    SheetView(state, seat, onAct, expanded) { onAbout(seat.id, it) }
}

/** A TopBar with a glyph before its title, which the shared one has no place for. */
@Composable
private fun SheetHead(state: GameState, seat: Seat, onBack: (() -> Unit)?) = Row(
    Modifier
        .fillMaxWidth()
        .grouped()
        .heightIn(min = touchTarget())
        .padding(start = if (onBack == null) 24.dp else 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) {
        IconAction(OrreryIcons.Back, "Back", onBack)
        Spacer(Modifier.width(4.dp))
    }
    SeatGlyph(seat.color, Modifier.size(28.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f), Arrangement.Center) {
        Text(
            seat.name,
            Modifier.semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        val under = listOfNotNull(
            "Eliminated".takeIf { state.isEliminated(seat.id) },
            state.faction(seat.id)?.name,
        ).joinToString(" · ")
        if (under.isNotEmpty()) Text(under, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun GameState.standing(seat: Seat): SeatState = when {
    isEliminated(seat.id) -> SeatState.Out
    seat.id in round.passed -> SeatState.Passed
    seat.id == activeSeat() -> SeatState.Active
    else -> SeatState.Waiting
}

private fun GameState.holdings(seat: Seat): String {
    val techs = ownedTechs(seat.id).size
    val word = if (techs == 1) "technology" else "technologies"
    return "${count(seat.id, Counter.TradeGoods)} TG · $techs $word"
}

/** What a trade is judged by, for a list that stands beside a sheet: short, so that eight seats are in sight. */
private fun GameState.tradable(seat: Seat): String {
    val held = "${count(seat.id, Counter.TradeGoods)} TG · ${count(seat.id, Counter.Commodities)} com · " +
        "${ownedTechs(seat.id).size} tech"
    if (planetsOf(seat.id).isEmpty()) return held
    val planets = planetValues(seat.id)
    return "$held · ${planets.resources} res · ${planets.influence} inf"
}
