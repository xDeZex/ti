package orrery.app.ui.galaxy

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement

const val MAP_STRING = "18,46,21,47,49,50,45,36,27,20,44,28,37,39,41,33,35,24,23,0,26,42,0,34,25,0,22,32,0,38,31," +
    "0,48,40,0,30,43"

/** From home to the drawn map; the map is drawn from the typed string. */
fun ComposeContentTestRule.openGalaxy(mapString: String) {
    onNodeWithText("Galaxy").performScrollTo().performClick()
    onNode(hasSetTextAction()).performTextInput(mapString)
    waitUntil(timeoutMillis = 10_000) {
        onAllNodesWithContentDescription("Centre:", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
}

/** From home to the draft, with a fixed seed. */
fun ComposeContentTestRule.openDraft(seed: String = "7") {
    onNodeWithText("Galaxy").performScrollTo().performClick()
    waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Draft").fetchSemanticsNodes().isNotEmpty() }
    onNodeWithText("Draft").performClick()
    waitUntil(timeoutMillis = 10_000) { hasNode("Seed") }
    onNode(hasSetTextAction() and hasText("Seed")).performTextReplacement(seed)
}

fun ComposeContentTestRule.hasNode(text: String): Boolean = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

/** All 18 picks: each turn the first button still open. */
fun ComposeContentTestRule.finishDraft() {
    onNodeWithText("Start draft").performScrollTo().performClick()
    repeat(18) {
        onAllNodes(isPick and isEnabled()).onFirst().performScrollTo().performClick()
    }
}

/** Every button that takes a position, a faction or a slice. */
private val isPick = SemanticsMatcher("is a pick") { node ->
    val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()
    node.config.contains(SemanticsActions.OnClick) && text !in setOf("Back", "Change setup", "Undo")
}
