package orrery.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.game.clock.Countdown
import orrery.game.clock.DecisionKind
import orrery.game.clock.pauseClock
import orrery.game.clock.pausedForBattle
import orrery.game.clock.resumeClock
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.seat

/**
 * The turn timer, where a game has one: [large] where it is read across the table, else one line. It is there to be
 * looked at and asks for nothing. Status is the whole table's and its lists need the height, so there it is one line
 * too. A low window has no line to give it, so there it is as wide as it needs and stands in the bar on top. [onOpen]
 * leads to the timer's own screen. Without [pausable] the pause is somebody else's.
 */
@Composable
fun TimerStrip(
    timer: RunningTimer?,
    large: Boolean,
    onAct: (Command) -> Unit,
    onOpen: (() -> Unit)? = null,
    pausable: Boolean = true,
) {
    val state = timer?.game ?: return
    val countdown = timer.countdown ?: return
    val low = LocalLow.current
    val spoken = state.spoken(countdown)
    val end = if (pausable) 0.dp else 12.dp
    Box(Modifier.grouped()) {
        Column(
            Modifier
                .then(if (low) Modifier else Modifier.fillMaxWidth())
                .stripGround(onOpen)
                .semantics(mergeDescendants = true) { contentDescription = spoken }
                .padding(start = if (low) 12.dp else sideMargin(), end = if (low) end else sideMargin() - 12.dp),
        ) {
            Row(
                Modifier.heightIn(min = touchTarget()),
                Arrangement.spacedBy(if (low) 12.dp else 16.dp),
                Alignment.CenterVertically,
            ) {
                Reading(
                    state,
                    countdown,
                    large && !low && countdown.decision.kind != DecisionKind.Status,
                    onOpen != null,
                )
                if (pausable) PauseOrResume(state, onAct)
            }
            if (!low) TimeLine(state, countdown, Modifier.padding(end = 12.dp, bottom = 4.dp))
        }
    }
}

/** Tappable things have a ground of their own, and by day a line. */
@Composable
private fun Modifier.stripGround(onOpen: (() -> Unit)?): Modifier {
    val colors = MaterialTheme.colorScheme
    if (onOpen == null) return background(colors.surfaceContainerLow)
    return background(colors.surfaceContainer)
        .then(itemLine()?.let { Modifier.border(it) } ?: Modifier)
        .clickable(onClickLabel = "Open the timer", onClick = onOpen)
}

@Composable
private fun PauseOrResume(state: GameState, onAct: (Command) -> Unit) = if (state.clock.paused) {
    BarAction("Resume", OrreryIcons.Resume, { onAct { resumeClock() } })
} else {
    BarAction("Pause", OrreryIcons.Pause, { onAct { pauseClock() } })
}

/** The digits, whose they are, and the bank. */
@Composable
private fun RowScope.Reading(state: GameState, countdown: Countdown, large: Boolean, opens: Boolean) {
    val expanded = LocalExpanded.current
    val low = LocalLow.current
    val type = MaterialTheme.typography
    val size = when {
        large -> if (expanded) 96.dp else 64.dp
        low -> 40.dp
        else -> if (expanded) 40.dp else 32.dp
    }
    // Why the clock stands says more than what is in the bank.
    val standing = if (state.pausedForBattle) "Battle pause" else state.standing(countdown)
    ClockDigits(state, countdown, size, spoken = null)
    if (large || low) {
        val name = when {
            low -> type.titleMedium
            expanded -> type.headlineLarge
            else -> type.titleLarge
        }
        val support = when {
            low -> type.bodyMedium
            expanded -> type.headlineSmall
            else -> type.titleMedium
        }
        Column(if (low) Modifier.widthIn(max = 112.dp) else Modifier.weight(1f)) {
            Owner(state, countdown, opens, Modifier, name)
            if (standing != null) Text(standing, maxLines = 1, overflow = TextOverflow.Ellipsis, style = support)
        }
    } else {
        // The bank goes under a name that needs the width, as every long one does with large text.
        FlowRow(
            Modifier.weight(1f),
            Arrangement.spacedBy(16.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Owner(state, countdown, opens, Modifier, type.titleLarge)
            if (standing != null) Text(standing, maxLines = 1, style = type.titleMedium)
        }
    }
}

/** Glyph and name, smaller rather than cut; where the whole table decides, that. */
@Composable
private fun Owner(state: GameState, countdown: Countdown, opens: Boolean, modifier: Modifier, style: TextStyle) =
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val seat = countdown.decision.seat?.let(state::seat)
        if (seat != null) SeatGlyph(seat.color, Modifier.size(if (LocalExpanded.current) 24.dp else 20.dp))
        Text(
            state.owner(countdown),
            Modifier.weight(1f, fill = false),
            autoSize = NameSize(style.fontSize, stacked = 0.8f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = style.forName(),
        )
        if (opens) Icon(OrreryIcons.Chevron, contentDescription = null, Modifier.size(16.dp))
    }
