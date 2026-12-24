package orrery.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

/** Scrolls to [text] and taps it. */
fun ComposeContentTestRule.tap(text: String) = onNodeWithText(text).performScrollTo().performClick()

/** Taps [text] where it is, so that it has to be there without scrolling. */
fun ComposeContentTestRule.tapAsShown(text: String) = onNodeWithText(text).performClick()

/** Scrolls to the sign described as [description] and taps it. */
fun ComposeContentTestRule.tapDescribed(description: String) = described(description).performClick()

/** Taps the sign described as [description] where it is, without scrolling. */
fun ComposeContentTestRule.tapDescribedAsShown(description: String) =
    onNodeWithContentDescription(description).performClick()

/** Scrolls to what is described as [description]. */
fun ComposeContentTestRule.described(description: String) = onNodeWithContentDescription(description).performScrollTo()

/** The way back, which stands above what scrolls. */
fun ComposeContentTestRule.back() = tapDescribedAsShown("Back")

/** [item] of the screen's "More" menu. */
fun ComposeContentTestRule.fromMore(item: String) {
    tapDescribedAsShown("More")
    tapAsShown(item)
}

/** Scrolls to [text] and sees it. */
fun ComposeContentTestRule.sees(text: String) = onNodeWithText(text).performScrollTo().assertIsDisplayed()

/** Scrolls to the button saying [text], not to a field or a heading with the same word, and taps it. */
fun ComposeContentTestRule.tapButton(text: String) =
    onNode(hasText(text) and hasClickAction() and !hasSetTextAction()).performScrollTo().performClick()

/** A button that stands below the scrolling pane. */
fun ComposeContentTestRule.pinned(text: String) = onNode(hasText(text) and hasClickAction())

private fun ComposeContentTestRule.shows(text: String) =
    onAllNodes(hasText(text, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

/** Fights a battle in Fast until it is over; the owners take their hits as suggested. */
fun ComposeContentTestRule.fightToTheEnd() {
    while (!shows("Done")) {
        if (shows("Roll the barrage")) {
            tapAsShown("Roll the barrage")
        } else if (shows("Fight round")) {
            onNode(hasText("Fight round", substring = true)).performClick()
        } else {
            if (shows("Suggest")) tapAsShown("Suggest")
            onNode(hasText("Take ", substring = true) and hasClickAction()).performClick()
        }
    }
}
