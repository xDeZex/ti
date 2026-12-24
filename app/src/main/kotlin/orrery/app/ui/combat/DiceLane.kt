package orrery.app.ui.combat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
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
import androidx.compose.ui.MotionDurationScale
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
import kotlinx.coroutines.withContext
import orrery.app.ui.design.dim
import orrery.app.ui.design.rememberTick
import orrery.catalog.UnitProfile
import orrery.catalog.label
import orrery.combat.RolledDie
import orrery.combat.Salvo

/**
 * Dice take their own time, whatever the system makes of animations, also when it has them off: the roll is what is
 * looked at here, not the way to it. Fast and "Show all" are there for who wants no motion.
 */
internal object DiceMotion : MotionDurationScale {
    override val scaleFactor = 1f
}

/** How far the dice of a salvo have come. Only those [tossed], by their place in it, move; the others lie. */
internal class Tumble(
    private val salvo: Salvo? = null,
    still: Boolean = true,
    val tossed: Set<Int> = salvo?.dice?.indices?.toSet().orEmpty(),
) {
    /** False while dice still roll; true when nothing was rolled yet. */
    var settled: Boolean by mutableStateOf(still)
        private set

    private val roll = DieRoll(tossed.size)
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
        withContext(DiceMotion) {
            progress.animateTo(1f, tween(roll.duration, easing = LinearEasing)) {
                val now = roll.landed(value * roll.duration)
                if (now > landed) onLanding()
                landed = now
            }
        }
        finish()
    }
}

/**
 * Follows [salvo]: a new one tumbles and settles die by die. One that was there at the first composition lies still, and
 * so does every one when [animated] is false. Where a salvo only changes, the dice [again] are thrown anew, and those that
 * joined it.
 *
 * @param plays how many plays there have been: the same dice can show the same faces twice
 */
@Composable
internal fun rememberTumble(salvo: Salvo?, animated: Boolean, again: Set<Int> = emptySet(), plays: Int = 0): Tumble {
    val opened = remember { Opened() }
    val last = remember { LastSalvo() }
    // One for each salvo, so that a new one rolls from the very composition that brings it and never shows its end.
    val tumble = remember(salvo, plays.takeIf { again.isNotEmpty() }) {
        val dice = salvo?.dice.orEmpty().indices.toSet()
        val tossed = last.salvo?.takeIf { it.isSameThrow(salvo) }
            ?.let { before -> dice.filter { it in again || it !in before.dice.indices }.toSet() } ?: dice
        Tumble(salvo, still = tossed.isEmpty() || !animated || !opened.yet, tossed)
    }
    SideEffect {
        opened.yet = true
        last.salvo = salvo
    }
    val tick = rememberTick()
    LaunchedEffect(tumble, tumble.settled, animated) {
        if (!animated) tumble.finish()
        if (!tumble.settled) tumble.run(tick)
    }
    return tumble
}

private class Opened(var yet: Boolean = false)

private class LastSalvo(var salvo: Salvo? = null)

private fun Salvo.isSameThrow(other: Salvo?) =
    other != null && round == other.round && side == other.side && roll == other.roll

/**
 * One side's dice. Before the roll [waiting] lie there face down, one per die with what it needs, and tremble while
 * [shaken]. Then [salvo], as far as [tumble] has come.
 *
 * @param owner whose dice they are, as it is read out
 * @param changes what was done to the hits since they were rolled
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
    owner: String? = null,
    fitted: Boolean = false,
    changes: String? = null,
) {
    val groups = remember(waiting, salvo) {
        if (salvo == null) {
            grouped(waiting.mapIndexed { place, (card, needs) -> Die(place, card, needs, rolled = null) })
        } else {
            grouped(salvo)
        }
    }
    val count = groups.sumOf { it.dice.size }
    if (salvo == null && count == 0) return
    val lies = salvo != null && tumble.lies(salvo)
    val said = when {
        salvo == null -> "To roll: " + groups.joinToString { "${it.dice.size} ${it.label}" }
        lies -> listOfNotNull(groups.said(salvo.hits), changes).joinToString()
        else -> "Rolling"
    }
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = listOfNotNull(owner, said).joinToString(". ")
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (lies) hits(hits) else counted(hits), style = MaterialTheme.typography.headlineLarge)
                if (lies && changes != null) Text(changes, style = MaterialTheme.typography.titleMedium)
            }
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
                    group.dice.forEach { die -> Spacer(look(die)) }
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
    val landing = remember(groups, tumble) { Landing(groups, tumble) }
    val hit by remember(landing, salvo) {
        derivedStateOf { if (salvo == null) emptyList() else landing.hits(tumble.time(salvo)) }
    }
    val style = MaterialTheme.typography.bodyMedium
    Text(
        groups.joinToString(" · ") { group ->
            val hits = group.dice.count { it in hit }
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
                    Spacer(look(die))
                }
            }
        }
    }
}

private val FittedSizes = listOf(56.dp, 50.dp, 44.dp, 38.dp, 32.dp, 28.dp, 24.dp, 20.dp)

@Composable
internal fun GroupLabel(group: DieGroup) =
    Text(group.label, color = MaterialTheme.colorScheme.dim, style = MaterialTheme.typography.labelMedium)

/** How to draw a die of this [size]. */
@Composable
private fun rememberLook(
    groups: List<DieGroup>,
    size: Dp,
    salvo: Salvo?,
    tumble: Tumble,
    shaken: Boolean,
): (Die) -> Modifier {
    val colors = MaterialTheme.colorScheme
    val numerals = rememberDieNumerals(size)
    val phase = if (shaken && salvo == null) rememberTremble() else null
    val landing = remember(groups, tumble) { Landing(groups, tumble) }
    return { die ->
        val rolled = die.rolled
        if (salvo == null || rolled == null) {
            Modifier.size(size).die(numerals, colors) { phase?.let { tremble(landing.order(die), it.value) } ?: Blank }
        } else {
            Modifier.size(size).die(numerals, colors, rolled) {
                landing.pose(die, rolled.face, tumble.time(salvo))
            }
        }
    }
}

private val Blank = DiePose(face = null, landed = false)

@Composable
internal fun rememberTremble(): State<Float> {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(phase) {
        withContext(DiceMotion) { phase.animateTo(1f, infiniteRepeatable(tween(1000, easing = LinearEasing))) }
    }
    return phase.asState()
}

/** How many of the dice of [salvo] that have landed hit. */
@Composable
internal fun hitsSoFar(salvo: Salvo, tumble: Tumble): Int {
    val hits by remember(salvo, tumble) {
        val landing = Landing(grouped(salvo), tumble)
        derivedStateOf { landing.hits(tumble.time(salvo)).sumOf { it.rolled?.worth ?: 0 } }
    }
    return hits
}

/** When each of the dice in [groups] comes down: those of [tumble] one after the other, as they stand in the lane. */
private class Landing(groups: List<DieGroup>, tumble: Tumble) {
    private val all = groups.flatMap { it.dice }
    private val places = all.withIndex().associate { (index, die) -> die.place to index }
    private val turns = all.map { it.place }.filter { it in tumble.tossed }.withIndex().associate { (n, at) -> at to n }
    private val roll = DieRoll(turns.size)

    fun order(die: Die): Int = turns[die.place] ?: places.getValue(die.place)

    fun hits(time: Float): List<Die> = all.filter { (it.rolled?.worth ?: 0) > 0 && lies(it, time) }

    fun pose(die: Die, face: Int, time: Float): DiePose =
        if (die.place in turns) roll.pose(order(die), face, time) else DiePose(face, landed = true)

    private fun lies(die: Die, time: Float) = turns[die.place]?.let { roll.lands(it) <= time } ?: true
}

/** [place] is the one it has in its salvo. */
internal class Die(val place: Int, val card: UnitProfile, val needs: Int, val rolled: RolledDie?)

/** The dice of one kind of ship that need the same. */
internal class DieGroup(val name: String, val needs: Int, val dice: List<Die>) {
    val label: String = when {
        needs <= 1 -> "$name always"
        needs > 10 -> "$name never"
        else -> "$name $needs+"
    }
}

internal fun grouped(salvo: Salvo): List<DieGroup> =
    grouped(salvo.dice.mapIndexed { place, die -> Die(place, die.card, die.needs, die) })

private fun grouped(dice: List<Die>): List<DieGroup> =
    dice.groupBy { it.card.type.label to it.needs }.map { (kind, same) -> DieGroup(kind.first, kind.second, same) }

private fun List<DieGroup>.said(hits: Int): String = joinToString("") { group ->
    val faces = group.dice.mapNotNull { it.rolled }.joinToString { die ->
        "${die.face}" + die.rerolled?.let { " rerolled from $it" }.orEmpty() +
            (if (die.plus != 0) " ${signed(die.plus)}" else "") +
            if (die.worth > 1) " counts ${hits(die.worth)}" else ""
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
