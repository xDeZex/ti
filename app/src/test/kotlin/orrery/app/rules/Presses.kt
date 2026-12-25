package orrery.app.rules

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput

// What is done on a screen to reach a state.

/**
 * How every state is entered. Not by touch: what comes when it is ready, such as the odds of a battle, moves what lies
 * around it, and a tap could land beside its target.
 */
internal fun SemanticsNodeInteraction.pressed(): SemanticsNodeInteraction {
    // A dock has nothing to scroll.
    runCatching { performScrollTo() }
    return performSemanticsAction(SemanticsActions.OnClick)
}

internal fun ComposeContentTestRule.press(text: String) = onNode(hasText(text) and hasClickAction()).pressed()

internal fun ComposeContentTestRule.pressDescribed(text: String) = onNodeWithContentDescription(text).pressed()

internal fun ComposeContentTestRule.type(field: String, text: String) =
    onNode(hasText(field) and hasSetTextAction()).performTextInput(text)

/** The menu of the first row that has one. */
internal fun ComposeContentTestRule.openRowMenu() =
    onAllNodesWithContentDescription("More: ", substring = true).onFirst().pressed()

internal fun ComposeContentTestRule.inSheet(text: String) =
    onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog())).pressed()
