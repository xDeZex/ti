package orrery.app.ui.combat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.dim
import orrery.app.ui.design.rememberTick
import orrery.catalog.UnitProfile
import orrery.catalog.label
import orrery.combat.RolledDie
import orrery.combat.Salvo

/** How far the dice of a salvo have come. */
internal class Tumble(private val salvo: Salvo? = null, still: Boolean = true) {
    /** False while dice still roll; true when nothing was rolled yet. */
    var settled: Boolean by mutableStateOf(still)
        private set

    private val roll = DieRoll(salvo?.dice?.size ?: 0)
    private val progress = Animatable(0f)

    /** Lets every die lie at once. */
    fun finish() {
        settled = true
    }

    /** Whether every die of [salvo] lies. Any other than the one this follows has long been lying. */
    fun lies(salvo: Salvo): Boolean = settled || salvo != this.salvo

    /** How long ago [salvo] was thrown, in milliseconds. It changes with every frame: read it where it is drawn. */
    fun time(salvo: Salvo): Float = if (lies(salvo)) Float.POSITIVE_INFINITY else progress.value * roll.duration

    /** Rolls to the end, with [onLanding] as dice come down: once for those of the same frame. */
    suspend fun run(onLanding: () -> Unit) {
        var landed = 0
        progress.animateTo(1f, tween(roll.duration, easing = LinearEasing)) {
            val now = roll.landed(value * roll.duration)
            if (now > landed) onLanding()
            landed = now
        }
        finish()
    }
}

/**
 * Follows [salvo]: a new one tumbles and settles die by die. One that was there at the first composition lies still, and
 * so does every one when [animated] is false.
 */
@Composable
internal fun rememberTumble(salvo: Salvo?, animated: Boolean): Tumble {
    val opened = remember { Opened() }
    // One for each salvo, so that a new one rolls from the very composition that brings it and never shows its end.
    val tumble = remember(salvo) { Tumble(salvo, still = salvo == null || !animated || !opened.yet) }
    SideEffect { opened.yet = true }
    val tick = rememberTick()
    LaunchedEffect(tumble, tumble.settled, animated) {
        if (!animated) tumble.finish()
        if (!tumble.settled) tumble.run(tick)
    }
    return tumble
}

private class Opened(var yet: Boolean = false)

/**
 * One side's dice. Before the roll [waiting] lie there face down, one per die with what it needs, and tremble while
 * [shaken]. Then [salvo], as far as [tumble] has come.
 *
 * @param fitted whether the dice are made small enough for the height there is, or are only counted where they are too many
 *   for it. How many they are in all and what they hit is then for others to say.
 */
@Composable
internal fun DiceLane(
    waiting: List<Pair<UnitProfile, Int>>,
    salvo: Salvo?,
    tumble: Tumble,
    shaken: Boolean,
    modifier: Modifier = Modifier,
    fitted: Boolean = false,
) {
    val groups = remember(waiting, salvo) {
        if (salvo == null) {
            grouped(waiting.map { (card, needs) -> Die(card, needs, rolled = null) })
        } else {
            grouped(salvo.dice.map { Die(it.card, it.needs, it) })
        }
    }
    val count = groups.sumOf { it.dice.size }
    if (salvo == null && count == 0) return
    val lies = salvo != null && tumble.lies(salvo)
    val said = when {
        salvo == null -> "To roll: " + groups.joinToString { "${it.dice.size} ${it.label}" }
        lies -> groups.said(salvo.hits)
        else -> "Rolling"
    }
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = said
            if (lies) liveRegion = LiveRegionMode.Polite
        },
        Arrangement.spacedBy(8.dp),
    ) {
        if (fitted) {
            FittedDice(groups, salvo, tumble, shaken)
            return@Column
        }
        Dice(groups, dieSize(count), salvo, tumble, shaken)
        if (salvo == null) {
            Text(
                if (count == 1) "1 die" else "$count dice",
                color = MaterialTheme.colorScheme.dim,
                style = MaterialTheme.typography.headlineLarge,
            )
        } else {
            val hits = hitsSoFar(salvo, tumble)
            Text(if (lies) hits(hits) else counted(hits), style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Composable
private fun Dice(groups: List<DieGroup>, size: Dp, salvo: Salvo?, tumble: Tumble, shaken: Boolean) {
    val look = rememberLook(groups, size, salvo, tumble, shaken)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupLabel(group)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    group.dice.forEachIndexed { place, die -> Spacer(look(group.first + place, die)) }
                }
            }
        }
    }
}

/** As large as the height allows, or counted by kind where even the smallest that can be read are too many. */
@Composable
private fun FittedDice(groups: List<DieGroup>, salvo: Salvo?, tumble: Tumble, shaken: Boolean) =
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val free = Constraints(maxWidth = constraints.maxWidth)
        val largest = FittedSizes.firstNotNullOfOrNull { size ->
            subcompose(size) { DenseDice(groups, size, salvo, tumble, shaken) }.single().measure(free)
                .takeIf { it.height <= constraints.maxHeight }
        }
        val shown = largest
            ?: subcompose(Unit) { CountedDice(groups, salvo, tumble) }.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) { shown.place(0, 0) }
    }

/** What waits of each kind, or how many of it have hit so far, in letters as large as the height allows. */
@Composable
private fun CountedDice(groups: List<DieGroup>, salvo: Salvo?, tumble: Tumble) {
    val roll = remember(groups) { DieRoll(groups.sumOf { it.dice.size }) }
    val landed by remember(groups, salvo, tumble) {
        derivedStateOf { if (salvo == null) 0 else roll.landed(tumble.time(salvo)) }
    }
    val style = MaterialTheme.typography.bodyMedium
    Text(
        groups.joinToString(" · ") { group ->
            val hits = group.dice.take((landed - group.first).coerceAtLeast(0)).count { it.rolled?.hits == true }
            val count = group.dice.size
            "${group.label}: " + if (salvo == null) dice(count) else "$hits of $count hit"
        },
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
        style = style.copy(lineHeight = 1.3.em),
    )
}

/** One kind of ship after the other, each named on the line of its dice. */
@Composable
private fun DenseDice(groups: List<DieGroup>, size: Dp, salvo: Salvo?, tumble: Tumble, shaken: Boolean) {
    val look = rememberLook(groups, size, salvo, tumble, shaken)
    val gap = size / 6
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        groups.forEach { group ->
            group.dice.forEachIndexed { place, die ->
                val last = place == group.dice.lastIndex
                Row(
                    Modifier.padding(end = if (last) 8.dp else 0.dp),
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    // Never alone at the end of a line.
                    if (place == 0) GroupLabel(group)
                    Spacer(look(group.first + place, die))
                }
            }
        }
    }
}

private val FittedSizes = listOf(56.dp, 50.dp, 44.dp, 38.dp, 32.dp, 28.dp, 24.dp, 20.dp)

@Composable
private fun GroupLabel(group: DieGroup) =
    Text(group.label, color = MaterialTheme.colorScheme.dim, style = MaterialTheme.typography.labelMedium)

/** How to draw a die of this [size], by its place in the lane. */
@Composable
private fun rememberLook(
    groups: List<DieGroup>,
    size: Dp,
    salvo: Salvo?,
    tumble: Tumble,
    shaken: Boolean,
): (Int, Die) -> Modifier {
    val colors = MaterialTheme.colorScheme
    val numerals = rememberDieNumerals(size)
    val phase = if (shaken && salvo == null) rememberTremble() else null
    val roll = remember(groups) { DieRoll(groups.sumOf { it.dice.size }) }
    return { index, die ->
        val rolled = die.rolled
        if (salvo == null || rolled == null) {
            Modifier.size(size).die(numerals, colors) { phase?.let { tremble(index, it.value) } ?: Blank }
        } else {
            Modifier.size(size).die(numerals, colors, rolled.hits, rolled.rerolled) {
                roll.pose(index, rolled.face, tumble.time(salvo))
            }
        }
    }
}

private val Blank = DiePose(face = null, landed = false)

@Composable
private fun rememberTremble(): State<Float> =
    rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)))

/** How many of the dice of [salvo] that have landed hit. */
@Composable
internal fun hitsSoFar(salvo: Salvo, tumble: Tumble): Int {
    val hits by remember(salvo, tumble) {
        val order = grouped(salvo.dice.map { Die(it.card, it.needs, it) }).flatMap { it.dice }.mapNotNull { it.rolled }
        val roll = DieRoll(order.size)
        derivedStateOf { order.take(roll.landed(tumble.time(salvo))).count { it.hits } }
    }
    return hits
}

private class Die(val card: UnitProfile, val needs: Int, val rolled: RolledDie?)

/** The dice of one kind of ship that need the same; [first] is the place of its first one in the lane. */
private class DieGroup(val name: String, val needs: Int, val first: Int, val dice: List<Die>) {
    val label: String = when {
        needs <= 1 -> "$name always"
        needs > 10 -> "$name never"
        else -> "$name $needs+"
    }
}

private fun grouped(dice: List<Die>): List<DieGroup> {
    var first = 0
    return dice.groupBy { it.card.type.label to it.needs }.map { (kind, same) ->
        DieGroup(kind.first, kind.second, first, same).also { first += same.size }
    }
}

private fun List<DieGroup>.said(hits: Int): String = joinToString("") { group ->
    val faces = group.dice.mapNotNull { it.rolled }.joinToString { die ->
        "${die.face}" + die.rerolled?.let { " rerolled from $it" }.orEmpty()
    }
    "${group.name}: $faces. "
} + hits(hits)

private fun hits(count: Int) = if (count == 0) "No hits" else counted(count)

private fun counted(hits: Int) = if (hits == 1) "1 hit" else "$hits hits"

private fun dieSize(count: Int): Dp = when {
    count <= 6 -> 44.dp
    count <= 12 -> 38.dp
    else -> 32.dp
}
