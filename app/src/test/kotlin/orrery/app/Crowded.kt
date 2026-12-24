package orrery.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertTrue
import orrery.app.ui.design.Brass
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

// The windows and names that a layout breaks on. No goldens: what must hold there is judged by [assertReads].

/** The narrow phone that many have, upright and on its side, less what the system's bars take. */
const val SMALL_PHONE = "w360dp-h716dp-port-420dpi"
const val SMALL_PHONE_SIDEWAYS = "w692dp-h312dp-land-420dpi"

/** A tablet on its short edge. */
const val TABLET_UPRIGHT = "w800dp-h1232dp-port-hdpi"

/** The largest text that Android's settings offer. */
const val LARGEST_TEXT = 2f

/** Two pairs begin alike, one name has no space, and one is as wide as letters get. */
val LONG_NAMES = listOf(
    "Maximiliana Featherstone",
    "Maximilian Featherington",
    "Bartholomew Oyelaran-Smythe",
    "Konstantinos Papadopoulos",
    "Wilhelmina van der Westhuizen",
    "WWWWWWWW MMMMMMMM",
    "Christopher-Alexander",
    "Christopher-Sebastian",
)

/** A game of [seats] players with [LONG_NAMES]. */
fun longNamed(seats: Int = 8, play: Script.() -> Unit = {}): Script =
    Script(createGame(defaultSeats(seats).map { it.copy(name = LONG_NAMES[it.id.index]) }, BASE_GAME)).apply(play)

/**
 * What must hold however little room there is: no word is broken, no text is cut or runs out of its
 * place, everything to tap is large enough and the brass button is whole. Needs native graphics, which measures text as
 * a device does. The picture is for the eye, in `build/outputs/crowded` as [name], and compared with nothing.
 */
fun ComposeContentTestRule.assertReads(name: String) {
    waitForIdle()
    val windows = onAllNodes(isRoot())
    val faults = List(windows.fetchSemanticsNodes().size) { window ->
        val node = windows[window]
        node.keepPicture(if (window == 0) name else "$name-$window")
        val all = node.unmergedRoot().all()
        all.mapNotNull(::unreadable) + node.smallTargets() +
            all.filter { Brass in it.config && !it.isWhole }.map { "the brass button is ${it.boundsInRoot}" }
    }.flatten()
    assertTrue(faults.isEmpty(), faults.joinToString("\n", prefix = "$name:\n"))
}

private fun unreadable(node: SemanticsNode): String? {
    if (SemanticsProperties.Text !in node.config || node.boundsInRoot.isEmpty) return null
    val results = mutableListOf<TextLayoutResult>()
    val measure = node.config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return null
    measure.action?.invoke(results)
    val layout = results.singleOrNull() ?: return null
    val text = layout.layoutInput.text.text
    val cut = (0 until layout.lineCount).any(layout::isLineEllipsized)
    return when {
        (0 until layout.lineCount - 1).map(layout::getLineEnd).any {
            text.isInsideWord(it)
        } -> "\"$text\" is broken in a word"

        cut -> "\"$text\" is cut"

        !cut && layout.isWiderThanItsPlace() -> "\"$text\" runs out of its place"

        else -> null
    }
}

/** `didOverflowWidth` counts the fraction of a pixel that is lost where the size is rounded. */
private fun TextLayoutResult.isWiderThanItsPlace() =
    (0 until lineCount).any { getLineRight(it) - getLineLeft(it) > size.width + 1 }

private fun String.isInsideWord(at: Int) =
    at in 1 until length && this[at - 1].isLetterOrDigit() && this[at].isLetterOrDigit()
