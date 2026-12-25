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
import androidx.compose.ui.graphics.Color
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
import orrery.app.ui.design.LocalExpanded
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

/**
 * How far the dice of one throw have come, which are a [Salvo] or [CardDice]. Only those [tossed], by their place in it,
 * move; the others lie.
 */
internal class Tumble(private val thrown: Any? = null, still: Boolean = true, val tossed: Set<Int> = emptySet()) {
    /** False while dice still roll; true when nothing was rolled yet. */
    var settled: Boolean by mutableStateOf(still)
        private set

    private val roll = DieRoll(tossed.size)
    private val progress = Animatable(0f)

    /** Lets every die lie at once. */
    fun finish() {
        settled = true
    }

    /** Whether every die of [dice] lies. Any others than those this follows have long been lying. */
    fun lies(dice: Any): Boolean = settled || dice != thrown

    /** How long ago [dice] were thrown, in milliseconds. It changes with every frame: read it where it is drawn. */
    fun time(dice: Any): Float = if (lies(dice)) Float.POSITIVE_INFINITY else progress.value * roll.duration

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
    Follow(tumble, animated)
    return tumble
}

/** As [rememberTumble], for the dice of a card, which never change once they are thrown. */
@Composable
internal fun rememberCardTumble(dice: CardDice?, animated: Boolean): Tumble {
    val opened = remember { Opened() }
    val tumble = remember(dice) {
        val all = dice?.faces?.indices?.toSet().orEmpty()
        Tumble(dice, still = all.isEmpty() || !animated || !opened.yet, all)
    }
    SideEffect { opened.yet = true }
    Follow(tumble, animated)
    return tumble
}

@Composable
private fun Follow(tumble: Tumble, animated: Boolean) {
    val tick = rememberTick()
    LaunchedEffect(tumble, tumble.settled, animated) {
        if (!animated) tumble.finish()
        if (!tumble.settled) tumble.run(tick)
    }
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
 * @param tint the colour of that player
 * @param changes what was done to the hits since they were rolled
 * @param fitted whether the dice are made small enough for the height there is, or are only counted where they are too many
 *   for it. How many they are in all and what they hit is then for others to say.
 * @param highest what the dice and the line below them keep to where the smallest dice allow it
 */
@Composable
internal fun DiceLane(
    waiting: List<Pair<UnitProfile, Int>>,
    salvo: Salvo?,
    tumble: Tumble,
    shaken: Boolean,
    modifier: Modifier = Modifier,
    owner: String? = null,
    tint: Color? = null,
    fitted: Boolean = false,
    changes: String? = null,
    highest: Dp = Dp.Infinity,
) {
    val groups = remember(waiting, salvo) {
        if (salvo == null) {
            grouped(waiting.mapIndexed { place, (card, needs) -> Die(place, card.type.label, needs, face = null) })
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
            FittedDice(groups, salvo, tumble, shaken, tint)
            return@Column
        }
        DiceWithin(highest - ResultLine, groups, dieSize(count), salvo, tumble, shaken, tint)
        if (salvo == null) {
            Text(
                if (count == 1) "1 die" else "$count dice",
                color = MaterialTheme.colorScheme.dim,
                style = MaterialTheme.typography.headlineLarge,
            )
        } else {
            val hits = hitsSoFar(groups, salvo, tumble)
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

/** As [Dice] of the [largest] size, or of the next that is no higher than [highest]. */
@Composable
private fun DiceWithin(
    highest: Dp,
    groups: List<DieGroup>,
    largest: Dp,
    thrown: Any?,
    tumble: Tumble,
    shaken: Boolean,
    tint: Color?,
) = SubcomposeLayout { constraints ->
    val sizes = LaneSizes.filter { it <= largest }
    val dice = sizes.firstNotNullOf { size ->
        subcompose(size) { Dice(groups, size, thrown, tumble, shaken, tint) }.single()
            .measure(constraints.copy(minHeight = 0))
            .takeIf { it.height <= highest.toPx() || size == sizes.last() }
    }
    layout(dice.width, dice.height) { dice.place(0, 0) }
}

/** What the count of the hits takes below the dice. */
private val ResultLine = 48.dp

/** Each kind under its name. */
@Composable
internal fun Dice(groups: List<DieGroup>, size: Dp, thrown: Any?, tumble: Tumble, shaken: Boolean, tint: Color?) {
    val look = rememberLook(groups, size, thrown, tumble, shaken, tint)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupLabel(group, large = size >= LargeDie)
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
private fun FittedDice(groups: List<DieGroup>, thrown: Any?, tumble: Tumble, shaken: Boolean, tint: Color?) =
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val free = Constraints(maxWidth = constraints.maxWidth)
        val count = groups.sumOf { it.dice.size }
        val area = constraints.maxWidth.toFloat() * constraints.maxHeight
        // Only what can fit is laid out to see whether it does.
        val possible = FittedSizes.filter {
            it.roundToPx() <= constraints.maxWidth && it.toPx() * it.toPx() * count <= area
        }
        val largest = possible.firstNotNullOfOrNull { size ->
            subcompose(size) { DenseDice(groups, size, thrown, tumble, shaken, tint) }.single().measure(free)
                .takeIf { it.height <= constraints.maxHeight }
        }
        val shown = largest
            ?: subcompose(Unit) { CountedDice(groups, thrown, tumble) }.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) { shown.place(0, 0) }
    }

/** What waits of each kind, or how many of it have hit so far, in letters as large as the height allows. */
@Composable
private fun CountedDice(groups: List<DieGroup>, thrown: Any?, tumble: Tumble) {
    val landing = remember(groups, tumble) { Landing(groups, tumble) }
    val hit by remember(landing, thrown) {
        derivedStateOf { if (thrown == null) emptyList() else landing.hits(tumble.time(thrown)) }
    }
    val style = MaterialTheme.typography.bodyMedium
    Text(
        groups.joinToString(" · ") { group ->
            val hits = group.dice.count { it in hit }
            val count = group.dice.size
            "${group.label}: " + if (thrown == null) dice(count) else "$hits of $count hit"
        },
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
        style = style.copy(lineHeight = 1.3.em),
    )
}

/** One kind of ship after the other, each named on the line of its dice. */
@Composable
private fun DenseDice(groups: List<DieGroup>, size: Dp, thrown: Any?, tumble: Tumble, shaken: Boolean, tint: Color?) {
    val look = rememberLook(groups, size, thrown, tumble, shaken, tint)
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
                    if (place == 0) GroupLabel(group, large = size >= LargeDie)
                    Spacer(look(die))
                }
            }
        }
    }
}

private val LaneSizes = listOf(88.dp, 72.dp, 56.dp, 44.dp, 38.dp, 32.dp)

private val FittedSizes = listOf(100.dp, 88.dp, 76.dp, 66.dp, 56.dp, 50.dp, 44.dp, 38.dp, 32.dp, 28.dp, 24.dp, 20.dp)

@Composable
internal fun GroupLabel(group: DieGroup, large: Boolean = false) = Text(
    group.label,
    color = MaterialTheme.colorScheme.dim,
    style = MaterialTheme.typography.run { if (large) titleLarge else labelMedium },
)

/** From this size on the dice are looked at from further away, and so is what they hit from. */
private val LargeDie = 56.dp

/** How to draw a die of this [size]. */
@Composable
private fun rememberLook(
    groups: List<DieGroup>,
    size: Dp,
    thrown: Any?,
    tumble: Tumble,
    shaken: Boolean,
    tint: Color?,
): (Die) -> Modifier {
    val colors = MaterialTheme.colorScheme
    val numerals = rememberDieNumerals(size)
    val phase = if (shaken && thrown == null) rememberTremble() else null
    val landing = remember(groups, tumble) { Landing(groups, tumble) }
    return { die ->
        val face = die.face
        if (thrown == null || face == null) {
            Modifier.size(size).die(numerals, colors, tint = tint) {
                phase?.let { tremble(landing.order(die), it.value) } ?: Blank
            }
        } else {
            Modifier.size(size).die(numerals, colors, die.rolled, hit = die.worth > 0, tint = tint) {
                landing.pose(die, face, tumble.time(thrown))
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

/** How many of the dice in [groups], which are those [thrown], have landed and hit. */
@Composable
internal fun hitsSoFar(groups: List<DieGroup>, thrown: Any, tumble: Tumble): Int {
    val hits by remember(thrown, tumble) {
        val landing = Landing(groups, tumble)
        derivedStateOf { landing.hits(tumble.time(thrown)).sumOf { it.worth } }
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

    fun hits(time: Float): List<Die> = all.filter { it.worth > 0 && lies(it, time) }

    fun pose(die: Die, face: Int, time: Float): DiePose =
        if (die.place in turns) roll.pose(order(die), face, time) else DiePose(face, landed = true)

    private fun lies(die: Die, time: Float) = turns[die.place]?.let { roll.lands(it) <= time } ?: true
}

/**
 * [place] is the one it has among those thrown with it, [kind] what rolls it, and [worth] how many hits it makes. More is
 * known of one that a ship has [rolled].
 */
internal class Die(
    val place: Int,
    val kind: String,
    val needs: Int,
    val face: Int?,
    val worth: Int = 0,
    val rolled: RolledDie? = null,
)

/** The dice of one kind of ship that need the same. */
internal class DieGroup(val name: String, val needs: Int, val dice: List<Die>) {
    val label: String = when {
        needs <= 1 -> "$name always"
        needs > 10 -> "$name never"
        else -> "$name $needs+"
    }
}

internal fun grouped(salvo: Salvo): List<DieGroup> =
    grouped(salvo.dice.mapIndexed { at, die -> Die(at, die.card.type.label, die.needs, die.face, die.worth, die) })

internal fun grouped(dice: List<Die>): List<DieGroup> =
    dice.groupBy { it.kind to it.needs }.map { (kind, same) -> DieGroup(kind.first, kind.second, same) }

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

/** For dice beside the ships. A tablet lies on the table, and is read from further away. */
@Composable
internal fun dieSize(count: Int): Dp {
    val far = LocalExpanded.current
    return when {
        count <= 6 -> if (far) 88.dp else 44.dp
        count <= 12 -> if (far) 72.dp else 38.dp
        else -> if (far) 56.dp else 32.dp
    }
}
