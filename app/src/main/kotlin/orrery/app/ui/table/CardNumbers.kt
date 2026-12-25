package orrery.app.ui.table

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.dim
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.round.cardsOf

/** The numbers of [seat]'s strategy cards, each in a frame like a card; a used one is struck through. */
@Composable
internal fun CardNumbers(state: GameState, seat: SeatId) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    state.cardsOf(seat).forEach { CardNumber(it.initiative, used = it.id in state.round.played) }
}

@Composable
private fun CardNumber(number: Int, used: Boolean) {
    val colors = MaterialTheme.colorScheme
    val expanded = LocalExpanded.current
    val type = MaterialTheme.typography
    val ink = if (used) colors.dim else colors.onSurface
    val shape = MaterialTheme.shapes.extraSmall
    Text(
        "$number",
        Modifier
            .then(if (used) Modifier.struck(ink) else Modifier)
            .border(1.dp, ink, shape)
            .widthIn(min = if (expanded) 36.dp else 24.dp)
            .padding(horizontal = 4.dp),
        color = ink,
        textAlign = TextAlign.Center,
        maxLines = 1,
        style = (if (expanded) type.headlineMedium else type.titleMedium).copy(fontWeight = FontWeight.Bold),
    )
}

/** A line from corner to corner, so that it is not told by the colour alone. */
private fun Modifier.struck(color: Color) = drawWithContent {
    drawContent()
    drawLine(color, Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2.dp.toPx())
}
