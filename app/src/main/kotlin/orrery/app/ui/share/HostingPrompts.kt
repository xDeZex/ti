package orrery.app.ui.share

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch

/** What the act is called wherever it is offered. */
const val TAKE_OVER = "Host from here"

/** Only people know whether the other device comes back, and two hosts would part the table. */
@Composable
fun TakeOverPrompt(onYes: () -> Unit, onNo: () -> Unit) = Confirmation(
    title = "Host the game from here?",
    consequence = "Do this on one device, when the other one is not coming back. The game as it is here then takes " +
        "the place of the one there, and all others follow this device.",
    act = TAKE_OVER,
    onYes = onYes,
    onNo = onNo,
)

/**
 * On the device that took over, when another comes with the game of an earlier host and the two may no longer be one.
 * [onAnswer] hears whether this one goes on. Only the buttons answer, because one of the games is replaced.
 */
@Composable
fun PartedPrompt(onAnswer: (here: Boolean) -> Unit) = AlertDialog(
    onDismissRequest = {},
    modifier = Modifier.wakesOnTouch().grouped(),
    title = { Text("Which game goes on?") },
    text = {
        Text(
            "Another device has this game too, and it went on there without this one. The one you choose replaces " +
                "the other, which is kept under All games.",
        )
    },
    confirmButton = { PrimaryButton("The one here", { onAnswer(true) }) },
    dismissButton = { SecondaryButton("The one there", { onAnswer(false) }) },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

@Composable
internal fun NewCodePrompt(onYes: () -> Unit, onNo: () -> Unit) = Confirmation(
    title = "Make a new code?",
    consequence = "Every other device is shut out until somebody types the new code there.",
    act = "New code",
    onYes = onYes,
    onNo = onNo,
)

/** Coming back takes the code, which is on the other device. */
@Composable
internal fun LeavePrompt(onYes: () -> Unit, onNo: () -> Unit) = Confirmation(
    title = "Leave the shared game?",
    consequence = "Taps here no longer reach the others. To come back, scan the code again.",
    act = "Leave",
    onYes = onYes,
    onNo = onNo,
)

/** Before another game takes the place of the one that is shared from here. */
@Composable
fun StopHostingPrompt(onYes: () -> Unit, onNo: () -> Unit) = Confirmation(
    title = "Stop sharing for another game?",
    consequence = "The other devices are cut off from the shared game until it is opened here again.",
    act = "Open the other game",
    onYes = onYes,
    onNo = onNo,
)

/** Before the game that is shared from here is deleted. */
@Composable
fun DeleteHostedPrompt(onYes: () -> Unit, onNo: () -> Unit) = Confirmation(
    title = "Delete the shared game?",
    consequence = "Sharing stops and the other devices are cut off. Undo brings the game back, and it is shared " +
        "again when you open it.",
    act = "Delete",
    onYes = onYes,
    onNo = onNo,
)

/** For what undo does not take back. */
@Composable
private fun Confirmation(title: String, consequence: String, act: String, onYes: () -> Unit, onNo: () -> Unit) =
    AlertDialog(
        onDismissRequest = onNo,
        modifier = Modifier.wakesOnTouch().grouped(),
        title = { Text(title) },
        text = { Text(consequence) },
        confirmButton = { PrimaryButton(act, onYes) },
        dismissButton = { SecondaryButton("Not now", onNo) },
        // Material's own ground is the tone of the button beside the brass one.
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
