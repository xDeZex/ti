package orrery.app.ui.design

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import orrery.game.SeatId
import orrery.game.clock.Countdown
import orrery.game.clock.DecisionKind
import orrery.game.clock.allowed
import orrery.game.clock.bank
import orrery.game.clock.countdown as countdownOf
import orrery.game.clock.pausedForBattle
import orrery.game.log.GameState
import orrery.game.score.isOver
import orrery.game.setup.nameOf
import orrery.store.Clock

/**
 * The turn timer of [game] at this second. Whatever reads it is composed again every second, so it is handed on as it
 * is and read only where it is shown.
 */
@Stable
class RunningTimer internal constructor(val game: GameState, private val now: State<Long>) {
    val countdown: Countdown? by derivedStateOf { game.countdownOf(now.value) }

    /** What [seat] has left in its bank. Composes again only when that changes, which it does for one seat at most. */
    @Composable
    fun bank(seat: SeatId): Long {
        val left by remember(this, seat) { derivedStateOf { game.bank(seat, now.value) ?: 0 } }
        return left
    }
}

/**
 * Null where nothing is timed: without a timer, once the game is over, and in one that is only looked at. A screen has
 * one of these and hands it on: it looks at the time again whenever a second of the running clock is over, while the
 * app is in sight, and at once for a new [game], as another device may have changed it. Nothing is counted here, so a
 * [clock] that is put right just shows another time.
 */
@Composable
fun rememberTimer(clock: Clock, game: GameState): RunningTimer? {
    if (game.clock.timer.rules == null || game.isOver() || LocalReadOnly.current) return null
    val now = remember(clock, game) { mutableLongStateOf(clock.now()) }
    val timer = remember(now) { RunningTimer(game, now) }
    val inSight = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(timer, inSight) {
        while (inSight) {
            now.longValue = clock.now()
            if (game.clock.paused) break
            delay(timer.countdown?.untilNextSecond() ?: break)
        }
    }
    return timer
}

/** How long to wait until [shown] shows another time. */
internal fun Countdown.untilNextSecond(): Long = LATE + if (isOver) 1_000 - over % 1_000 else (left - 1) % 1_000 + 1

/** A little late rather than early: the device's two clocks are not quite the same. */
private const val LATE = 15L

/** "4:05" with every second begun counted, so that it shows 0:00 when the time is over. */
fun countdown(millis: Long): String = digits((millis + 999) / 1_000)

private fun digits(seconds: Long) = "${seconds / 60}:${"%02d".format(seconds % 60)}"

internal val Countdown.isOver: Boolean get() = left <= 0

/** The clock as it is read: what is left, or "+0:40" beyond it, where only full seconds count. */
internal fun Countdown.shown(): String = if (isOver) "+" + digits(over / 1_000) else countdown(left)

/** The bank that is still to come, or what the digits count once the allowance is used up; null without a bank. */
fun GameState.standing(countdown: Countdown): String? = when {
    countdown.isOver -> "Over time"
    countdown.allowance <= 0 -> "From the bank"
    countdown.decision.seat == null || (countdown.bank == 0L && clock.timer.rules?.bank == 0L) -> null
    else -> "Bank ${orrery.app.ui.design.countdown(countdown.bank)}"
}

/** Whose clock it is, in words. */
internal fun GameState.owner(countdown: Countdown): String = countdown.decision.run {
    seat?.let(::nameOf) ?: when (kind) {
        DecisionKind.Talk -> "Before the vote"
        DecisionKind.Secondary -> "This card"
        else -> "Everyone"
    }
}

/** The clock as a person would say it: in whole minutes, and in tens of seconds at the end. */
fun GameState.spoken(countdown: Countdown): String {
    val time = with(countdown) {
        when {
            isOver -> (if (over < MINUTE) "less than a minute" else minutes(over / MINUTE)) + " over time"
            allowance <= 0 -> "${roughly(bank)} left in the bank"
            decision.seat != null && bank > 0 -> "${roughly(allowance)} left, then ${roughly(bank)} in the bank"
            else -> "${roughly(allowance)} left"
        }
    }
    val paused = when {
        pausedForBattle -> ", paused for the battle"
        clock.paused -> ", paused"
        else -> ""
    }
    return "${owner(countdown)}: $time$paused"
}

private const val MINUTE = 60_000L
private const val TEN_SECONDS = 10_000L

private fun minutes(count: Long) = if (count == 1L) "1 minute" else "$count minutes"

private fun roughly(millis: Long) = when {
    millis < MINUTE -> "under ${(millis + TEN_SECONDS - 1) / TEN_SECONDS * 10} seconds"
    millis % MINUTE == 0L -> minutes(millis / MINUTE)
    else -> "over ${minutes(millis / MINUTE)}"
}

/**
 * [countdown] in digits [size] high, whatever the font size: they are large already. They keep the room of "10:00", so
 * that nothing beside them moves when a digit goes. TalkBack says them as [spoken], or not where something around them
 * does.
 */
@Composable
fun ClockDigits(
    state: GameState,
    countdown: Countdown,
    size: Dp,
    modifier: Modifier = Modifier,
    spoken: String? = state.spoken(countdown),
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge.copy(
        fontSize = with(density) { size.toSp() },
        lineHeight = 1.em,
    )
    val room = remember(measurer, style) {
        listOf("00:00", "+0:00").maxOf { measurer.measure(it, style, softWrap = false).size.width }
    }
    val said = if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken }
    Text(
        countdown.shown(),
        modifier.widthIn(min = with(density) { room.toDp() }).then(said),
        color = when {
            countdown.isOver -> colors.error
            state.clock.paused -> colors.dim
            else -> colors.onSurface
        },
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        style = style,
    )
}

/**
 * How much is left of the whole: a long piece for the allowance and, where there is a bank, a short one for it. They
 * empty one after the other, so the line tells by its shape which of them runs.
 */
@Composable
fun TimeLine(state: GameState, countdown: Countdown, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val colors = MaterialTheme.colorScheme
    val left = if (state.clock.paused) colors.outline else colors.onSurface
    val allowance = share(countdown.allowance, state.allowed(countdown.decision))
    val whole = maxOf(state.clock.timer.rules?.bank ?: 0, countdown.bank)
    val bank = if (countdown.decision.seat == null || whole == 0L) null else share(countdown.bank, whole)
    Spacer(
        modifier.fillMaxWidth().height(height).drawBehind {
            fun piece(from: Float, width: Float, share: Float) {
                val round = CornerRadius(size.height / 2)
                fun bar(color: Color, length: Float) =
                    drawRoundRect(color, Offset(from, 0f), Size(length, size.height), round)
                bar(colors.surfaceContainerHighest, width)
                if (share > 0) bar(left, (width * share).coerceAtLeast(size.height))
            }
            if (bank == null) {
                piece(0f, size.width, allowance)
            } else {
                val gap = 6.dp.toPx()
                val long = (size.width - gap) * 2 / 3
                piece(0f, long, allowance)
                piece(long + gap, size.width - gap - long, bank)
            }
        },
    )
}

private fun share(part: Long, whole: Long): Float = if (whole <= 0) 0f else (part.toFloat() / whole).coerceIn(0f, 1f)
