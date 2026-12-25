package orrery.app.ui.design

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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

/**
 * Passes for [seat], and says for whom where somebody else plays on this device. In the table view it may be [narrow],
 * and the word needs the width more than the edges do.
 */
@Composable
fun PassButton(seat: Seat, onClick: () -> Unit, modifier: Modifier = Modifier, narrow: Boolean = false) = when {
    !concerns(seat.id) -> ActFor(seat, "Pass for ${seat.name}", "Pass for", onClick, modifier, narrow)
    narrow -> SecondaryButton("Pass", onClick, modifier, contentPadding = PaddingValues(8.dp))
    else -> SecondaryButton("Pass", onClick, modifier)
}

/** Ends the turn of [seat], and says whose it is where somebody else plays on this device. [style] is the table view's. */
@Composable
fun EndTurnButton(seat: Seat, onClick: () -> Unit, modifier: Modifier = Modifier, style: TextStyle? = null) = when {
    !concerns(seat.id) -> ActFor(seat, "End ${seat.name}'s turn", "End turn", onClick, modifier, style != null)

    style == null -> PrimaryButton("End turn", onClick, modifier)

    // Beside an edge of the table the word needs the width more than the edges do.
    else -> PrimaryButton("End turn", onClick, modifier, style = style, contentPadding = PaddingValues(8.dp))
}

@Composable
private fun ActFor(
    seat: Seat,
    sentence: String,
    act: String,
    onClick: () -> Unit,
    modifier: Modifier,
    narrow: Boolean,
) = if (narrow) {
    SecondaryButton(
        sentence,
        onClick,
        modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) { NamedAct(sentence, act, seat.name, it) }
} else {
    SecondaryButton(sentence, onClick, modifier)
}

/** Read from where the table view stands or lies, text is no smaller than this. */
private val LeastText = 14.dp

/**
 * [sentence] in whole words on at most two lines, smaller if it must. Where it does not fit, the [act] stands over the
 * [name], which is then all that can be cut, at its end. TalkBack still says the sentence.
 */
@Composable
private fun NamedAct(sentence: String, act: String, name: String, style: TextStyle) = BoxWithConstraints {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val room = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
    val centred = style.copy(textAlign = TextAlign.Center)
    val (shown, size) = remember(sentence, act, name, centred, room, density, measurer) {
        // What is smaller stands closer too, so that a row one line high takes two.
        val smaller = generateSequence(1f - STEP) { it - STEP }
            .map { centred.copy(fontSize = centred.fontSize * it, lineHeight = 1.25.em) }
            .takeWhile { with(density) { it.fontSize.toDp() } >= LeastText }
        val sizes = listOf(centred) + smaller
        val stacked = "$act\n$name"
        listOf(sentence, stacked).firstNotNullOfOrNull { text ->
            sizes.firstOrNull { measurer.measure(text, it, maxLines = 2, constraints = room).holds(2) }
                ?.let { text to it }
        } ?: (stacked to sizes.last())
    }
    Text(
        shown,
        if (shown == sentence) Modifier else Modifier.semantics { contentDescription = sentence },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = size,
    )
}

private const val STEP = 0.0625f
