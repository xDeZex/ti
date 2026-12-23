package orrery.app.ui.galaxy

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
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
    onNodeWithText("Galaxy and draft").performScrollTo().performClick()
    onNode(hasSetTextAction()).performTextInput(mapString)
    waitUntil(timeoutMillis = 10_000) {
        onAllNodesWithContentDescription("Centre:", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
}

/** From home to the draft, with a fixed seed. */
fun ComposeContentTestRule.openDraft(seed: String = "7") {
    onNodeWithText("Galaxy and draft").performScrollTo().performClick()
    waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Draft").fetchSemanticsNodes().isNotEmpty() }
    onNodeWithText("Draft").performClick()
    waitUntil(timeoutMillis = 10_000) { hasNode("Seed") }
    onNode(hasSetTextAction() and hasText("Seed")).performTextReplacement(seed)
}

fun ComposeContentTestRule.hasNode(text: String): Boolean = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

/** A tap on something in a page or a dock: a dock has nothing to scroll. */
fun SemanticsNodeInteraction.tapped(): SemanticsNodeInteraction {
    runCatching { performScrollTo() }
    return performClick()
}

/** A row that can be picked now. */
val openPick: SemanticsMatcher = hasTestTag("pick") and isEnabled() and hasClickAction()

/** Shows the rows of [kind] and picks the one called [title]. */
fun ComposeContentTestRule.choose(kind: String, title: String) {
    onNodeWithText(kind).performClick()
    onNode(hasTestTag("pick") and hasText(title)).tapped()
}

/** [count] picks: each turn the first row still open of the kind shown. */
fun ComposeContentTestRule.pickFirst(count: Int) = repeat(count) { onAllNodes(openPick).onFirst().tapped() }

/** From the setup through all 18 picks. */
fun ComposeContentTestRule.finishDraft() {
    onNodeWithText("Start draft").performClick()
    pickFirst(18)
}
