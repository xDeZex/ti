package orrery.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Wherever [text] is written, no word of it is broken or cut. Only native graphics measures text as a device does. */
fun ComposeContentTestRule.assertWordsWhole(text: String) {
    val nodes = onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue(nodes.isNotEmpty(), "$text is not written")
    nodes.forEach { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        val shown = layout.layoutInput.text.text
        val lines = (0 until layout.lineCount).map { shown.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
        val broken = lines.zipWithNext().filter { (one, next) ->
            next.first() == '-' || (one.last().isLetterOrDigit() && next.first().isLetterOrDigit())
        }
        assertEquals(emptyList(), broken, "$text is broken: $lines")
        assertTrue(!layout.isLineEllipsized(layout.lineCount - 1), "$text is cut: $lines")
    }
}
