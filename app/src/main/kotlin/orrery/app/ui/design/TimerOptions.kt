package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import orrery.game.clock.TimerRules

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND

/**
 * The times a key steps through, from [least] to [most]. Each of [bands] is up to where a step of its size leads, so
 * that the steps grow with the time and no value is many taps away.
 */
private class Steps(val least: Long, val most: Long, private vararg val bands: Pair<Long, Long>) {
    /** The next step above [time]. */
    fun more(time: Long): Long = step { time < it }.let { ((time / it + 1) * it).coerceIn(least, most) }

    /** The next step below [time]. */
    fun less(time: Long): Long = step { time <= it }.let { ((time - 1) / it * it).coerceIn(least, most) }

    private fun step(reaches: (Long) -> Boolean): Long = (
        bands.firstOrNull {
            reaches(it.first)
        } ?: bands.last()
        ).second
}

private class Allowance(
    val label: String,
    val support: String?,
    val steps: Steps,
    val of: (TimerRules) -> Long,
    val set: TimerRules.(Long) -> TimerRules,
)

private val ALLOWANCES = listOf(
    Allowance(
        "A turn",
        null,
        Steps(
            30 * SECOND,
            60 * MINUTE,
            5 * MINUTE to 30 * SECOND,
            10 * MINUTE to MINUTE,
            60 * MINUTE to 5 * MINUTE,
        ),
        { it.turn },
        { copy(turn = it) },
    ),
    Allowance(
        "Bank",
        "Each player's extra time for the game",
        Steps(0, 120 * MINUTE, 10 * MINUTE to MINUTE, 30 * MINUTE to 5 * MINUTE, 120 * MINUTE to 10 * MINUTE),
        { it.bank },
        { copy(bank = it) },
    ),
    Allowance(
        "Picks, votes, secondaries",
        "Each pick and vote, and everyone's secondaries",
        Steps(
            15 * SECOND,
            10 * MINUTE,
            2 * MINUTE to 15 * SECOND,
            5 * MINUTE to 30 * SECOND,
            10 * MINUTE to MINUTE,
        ),
        { it.choice },
        { copy(choice = it) },
    ),
    Allowance(
        "Everyone together",
        "Status phase, and talk on an agenda",
        Steps(0, 30 * MINUTE, 3 * MINUTE to 30 * SECOND, 10 * MINUTE to MINUTE, 30 * MINUTE to 5 * MINUTE),
        { it.table },
        { copy(table = it) },
    ),
    Allowance(
        "Added each round",
        "To every bank, with a new round",
        Steps(0, 30 * MINUTE, 3 * MINUTE to 30 * SECOND, 10 * MINUTE to MINUTE, 30 * MINUTE to 5 * MINUTE),
        { it.roundBonus },
        { copy(roundBonus = it) },
    ),
)

/** The first of [ALLOWANCES] are the two that tables talk about; the rest wait behind a row. */
private const val SHOWN = 2

/**
 * What the turn timer allows, before a game and during it; rows of a section. [rules] is null while it is off, and
 * switching it on gives [initial]. [onChange] gets the change that was tapped, to be made to the rules as they are
 * then. Without it the rows only inform.
 */
@Composable
fun TimerOptions(
    rules: TimerRules?,
    initial: TimerRules = TimerRules.Default,
    onChange: (((TimerRules?) -> TimerRules?) -> Unit)?,
) {
    var more by rememberSaveable { mutableStateOf(false) }
    val off = "Counts down turns, picks and votes"
    if (onChange == null) {
        ListRow("Turn timer", onClick = null, support = if (rules == null) "Off" else "On")
    } else {
        SwitchRow(
            "Turn timer",
            rules != null,
            { on -> onChange { if (on) it ?: initial else null } },
            support = off.takeIf { rules == null },
        )
    }
    if (rules == null) return
    val row: @Composable (Allowance) -> Unit = { AllowanceRow(it, rules, onChange) }
    ALLOWANCES.take(SHOWN).forEach { row(it) }
    ListRow(
        "More times",
        { more = !more },
        support = "Picks and votes, everyone together, added each round",
        trailing = {
            val icon = if (more) OrreryIcons.ChevronDown else OrreryIcons.Chevron
            Icon(icon, contentDescription = null, Modifier.size(20.dp))
        },
    )
    if (more) ALLOWANCES.drop(SHOWN).forEach { row(it) }
}

/** One time of the rules: a stepper, or what it is where nothing can be changed. */
@Composable
private fun AllowanceRow(
    allowance: Allowance,
    rules: TimerRules,
    onChange: (((TimerRules?) -> TimerRules?) -> Unit)?,
) {
    val time = allowance.of(rules)
    val none = time == 0L && allowance.steps.least == 0L
    val shown = if (none) "None" else countdown(time)
    if (onChange == null) {
        ListRow(allowance.label, onClick = null, support = shown)
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(allowance.label, style = MaterialTheme.typography.titleMedium)
                allowance.support?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            TimeKeys(
                shown,
                less = "${allowance.label}: less",
                more = "${allowance.label}: more",
                onLess = { onChange { it?.step(allowance, allowance.steps::less) } },
                onMore = { onChange { it?.step(allowance, allowance.steps::more) } },
                canLess = time > allowance.steps.least,
                canMore = time < allowance.steps.most,
            )
        }
    }
}

private fun TimerRules.step(allowance: Allowance, next: (Long) -> Long): TimerRules =
    allowance.set(this, next(allowance.of(this)))

/** A time between the keys that change it; [less] and [more] say what each does. */
@Composable
fun TimeKeys(
    time: String,
    less: String,
    more: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    canLess: Boolean = true,
    canMore: Boolean = true,
) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    val target = touchTarget()
    Key("−", onLess, Modifier.size(target), canLess, less)
    Text(
        time,
        Modifier.widthIn(min = 64.dp),
        textAlign = TextAlign.Center,
        maxLines = 1,
        style = MaterialTheme.typography.headlineSmall,
    )
    Key("+", onMore, Modifier.size(target), canMore, more)
}
