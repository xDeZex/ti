package orrery.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertTrue
import orrery.app.ui.design.Brass
import orrery.app.ui.design.Grouped
import orrery.game.PlayerColor

/** Shows every [StillTheme] by day, whatever was asked for. */
internal var auditDay by mutableStateOf(false)

private const val CONTRAST = 4.5f

/** A pixel lost where a layout shares out its space is not a fault. */
private const val ROUNDING = 1f

/** What is smaller to tap than docs/UX.md asks: 48 dp, or 64 in an expanded window. One line each. */
internal fun SemanticsNodeInteraction.smallTargets(): List<String> = smallTargets(fetchSemanticsNode())

/**
 * The texts that stand out less than 4.5 to 1, one line each. Read from the pixels, so it holds for whatever is really
 * drawn behind the text. [covered] is left out.
 */
internal fun SemanticsNodeInteraction.faintTexts(covered: String? = null): List<String> =
    // Unmerged: in a tile of several texts each is judged for itself.
    (fetchSemanticsNode().root as RootForTest).let {
        faintTexts(it.drawn(), it.semanticsOwner.unmergedRootSemanticsNode, covered)
    }

/** R1 of docs/UX.md: at most one brass button in this window, one line when there are more. */
internal fun SemanticsNodeInteraction.extraBrass(): List<String> {
    val brass = unmergedRoot().all().filter { Brass in it.config }
    if (brass.size <= 1) return emptyList()
    return listOf("${brass.size} brass buttons: " + brass.joinToString { "\"${it.spoken}\"" })
}

/** R15: what can be tapped on the bare background, outside every group, dock and bar, one line each. */
internal fun SemanticsNodeInteraction.ungrouped(): List<String> =
    unmergedRoot().loose().map { "\"${it.spoken}\" stands in no group" }

/** A dialog and a sheet of its own are windows of their own, so each root is judged by itself. */
fun ComposeContentTestRule.assertOneBrass() = assertInEveryWindow { it.extraBrass() }

/**
 * R20 and R21: what can be tapped has words on it, but for the few signs everybody knows, and the way back is one of
 * those, not a button that says so. The players' marks are what is chosen, not icons for it.
 */
internal fun SemanticsNodeInteraction.unlabelledIcons(): List<String> = unmergedRoot().all()
    .filter { SemanticsActions.OnClick in it.config && SemanticsActions.SetText !in it.config }
    .mapNotNull { node ->
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
        val written = node.all().mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }.flatten()
        when {
            written.any { it.text == "Back" } -> "\"Back\" is written on a button"
            written.isEmpty() && !signs.matches(said) -> "\"$said\" is an icon without a label"
            else -> null
        }
    }

private val signs =
    Regex("Back|Close|Cancel|More(: .*)?|Delete|.* (plus|minus) \\d+|" + PlayerColor.entries.joinToString("|"))

/** See [ungrouped]. */
fun ComposeContentTestRule.assertGrouped() = assertInEveryWindow { it.ungrouped() }

/** R6 of docs/UX.md: a screen to look things up on has no brass. What a dialog over it asks is another matter. */
fun ComposeContentTestRule.assertNoBrass() =
    onAllNodes(brass and !inDialog, useUnmergedTree = true).assertCountEquals(0)

/** R4: brass stands still in its dock, so that it is always in the same place; it does not scroll with the screen. */
fun ComposeContentTestRule.assertBrassStandsStill() =
    onAllNodes(brass and !inDialog and hasAnyAncestor(scrolls), useUnmergedTree = true).assertCountEquals(0)

/** What every screen holds: [assertOneBrass] and [assertGrouped]. */
fun ComposeContentTestRule.assertScreenRules() {
    assertOneBrass()
    assertGrouped()
}

/** See [unlabelledIcons]. */
fun ComposeContentTestRule.assertIconsLabelled() = assertInEveryWindow { it.unlabelledIcons() }

private val brass = SemanticsMatcher.keyIsDefined(Brass)
private val inDialog = hasAnyAncestor(isDialog())
private val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

private fun ComposeContentTestRule.assertInEveryWindow(faults: (SemanticsNodeInteraction) -> List<String>) {
    val windows = onAllNodes(isRoot())
    val found = List(windows.fetchSemanticsNodes().size) { faults(windows[it]) }.flatten()
    assertTrue(found.isEmpty(), found.joinToString("\n", prefix = "\n"))
}

/** Unmerged, so that what lies inside something that can be tapped as a whole is seen too. */
internal fun SemanticsNodeInteraction.unmergedRoot(): SemanticsNode =
    (fetchSemanticsNode().root as RootForTest).semanticsOwner.unmergedRootSemanticsNode

private fun SemanticsNode.loose(grouped: Boolean = false): List<SemanticsNode> {
    val here = listOfNotNull(takeIf { !grouped && SemanticsActions.OnClick in config })
    return here + children.flatMap { it.loose(grouped || Grouped in config) }
}

/** The label of this, or of the first thing in it that has one. */
private val SemanticsNode.spoken: String
    get() = all().map { it.label }.firstOrNull { it != "unnamed" } ?: "unnamed"

/** The view this is in, drawn anew: `captureToImage` waits for a frame that never comes under Robolectric. */
internal fun RootForTest.drawn(): PixelMap = bitmap().asImageBitmap().toPixelMap()

private fun RootForTest.bitmap(): Bitmap {
    val view = (this as ViewRootForTest).view
    return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
}

/** A picture to look at, which no test compares. */
internal fun SemanticsNodeInteraction.keepPicture(name: String) {
    val file = File("build/outputs/crowded/$name.png").also { it.parentFile?.mkdirs() }
    val drawn = (fetchSemanticsNode().root as RootForTest).bitmap()
    file.outputStream().use { drawn.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

internal fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

private val SemanticsNode.density get() = Density(layoutInfo.density.density)

private val SemanticsNode.label: String
    get() = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
        ?: config.getOrNull(SemanticsProperties.EditableText)?.text
        ?: "unnamed"

private fun smallTargets(root: SemanticsNode): List<String> {
    val density = root.density
    val width = with(density) { root.size.width.toDp() }
    val height = with(density) { root.size.height.toDp() }
    val least = with(density) { (if (width >= 840.dp && height >= 480.dp) 64.dp else 48.dp).toPx() }
    return root.all()
        .filter { it.config.contains(SemanticsActions.OnClick) && !it.boundsInRoot.isEmpty }
        .filter { it.size.width < least - ROUNDING || it.size.height < least - ROUNDING }
        .map { node ->
            val (w, h) = with(density) { node.size.width.toDp().value to node.size.height.toDp().value }
            "target \"${node.label}\" is " + "%.0f x %.0f dp".format(w, h)
        }
}

private fun faintTexts(pixels: PixelMap, root: SemanticsNode, covered: String?): List<String> = root.enabled()
    // A strip at the edge of what scrolls shows too little of a text to judge it.
    .filter { SemanticsProperties.Text in it.config && it.isWhole && it.label != covered }
    .mapNotNull { node ->
        val ratio = pixels.contrast(node.boundsInRoot) ?: return@mapNotNull null
        ("text \"${node.label}\" has contrast " + "%.1f".format(ratio)).takeIf { ratio < CONTRAST }
    }

/**
 * Everything but what cannot be used now, which is faint on purpose, and what is not placed, which is not drawn: a layout
 * may measure more than it shows.
 */
private fun SemanticsNode.enabled(): List<SemanticsNode> {
    val judged = SemanticsProperties.Disabled !in config && layoutInfo.isPlaced
    return if (judged) listOf(this) + children.flatMap { it.enabled() } else emptyList()
}

/** Whether all of it is in sight; its area is the same when it is turned. */
internal val SemanticsNode.isWhole: Boolean
    get() = boundsInRoot.run { width * height } >= 0.98f * size.width * size.height

/** Between the commonest colour in [area], its ground, and the one furthest from it; null when there is one colour. */
internal fun PixelMap.contrast(area: Rect): Float? {
    val counts = HashMap<Color, Int>()
    for (y in max(0, floor(area.top).toInt()) until min(height, ceil(area.bottom).toInt())) {
        for (x in max(0, floor(area.left).toInt()) until min(width, ceil(area.right).toInt())) {
            counts.merge(this[x, y], 1, Int::plus)
        }
    }
    val ground = counts.maxByOrNull { it.value }?.key ?: return null
    return counts.keys.maxOf { it.against(ground) }.takeIf { counts.size > 1 }
}

/** The contrast ratio of WCAG 2. */
internal fun Color.against(other: Color): Float {
    val (dark, light) = listOf(luminance(), other.luminance()).sorted()
    return (light + 0.05f) / (dark + 0.05f)
}
