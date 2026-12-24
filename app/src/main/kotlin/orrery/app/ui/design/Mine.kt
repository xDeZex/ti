package orrery.app.ui.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import orrery.game.Seat
import orrery.game.SeatId

/**
 * The seats whose players play on this device, among several that share the game. Without any this is the table, and
 * every act is put forward as on a single device.
 */
val LocalMine = compositionLocalOf { emptySet<SeatId>() }

/** Whether what [seat] has to do is put forward here. If not it can still be done, but it is not brass. */
@Composable
fun concerns(seat: SeatId): Boolean = LocalMine.current.let { it.isEmpty() || seat in it }

/** Ends the turn of [seat], and says whose it is where somebody else plays on this device. */
@Composable
fun EndTurnButton(seat: Seat, onClick: () -> Unit, modifier: Modifier = Modifier, style: TextStyle? = null) = when {
    !concerns(seat.id) -> SecondaryButton("End ${seat.name}'s turn", onClick, modifier)

    style == null -> PrimaryButton("End turn", onClick, modifier)

    // Beside an edge of the table the word needs the width more than the edges do.
    else -> PrimaryButton("End turn", onClick, modifier, style = style, contentPadding = PaddingValues(8.dp))
}
