package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import orrery.catalog.UnitProfile
import orrery.combat.Salvo

/** How far the dice of a salvo have come. */
internal class Tumble {
    /** False while dice still roll; true when nothing was rolled yet. */
    val settled: Boolean get() = TODO()

    /** Lets every die lie at once. */
    fun finish(): Unit = TODO()
}

/**
 * Follows [salvo]: a new one tumbles and settles die by die. One that was there at the first composition lies still, and
 * so does every one when [animated] is false.
 */
@Composable
internal fun rememberTumble(salvo: Salvo?, animated: Boolean): Tumble = TODO()

/**
 * One side's dice. Before the roll [waiting] lie there face down, one per die with what it needs, and tremble while
 * [shaken]. Then [salvo], as far as [tumble] has come.
 */
@Composable
internal fun DiceLane(
    waiting: List<Pair<UnitProfile, Int>>,
    salvo: Salvo?,
    tumble: Tumble,
    shaken: Boolean,
    modifier: Modifier = Modifier,
): Unit = TODO()
