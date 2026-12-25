package orrery.app.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SharingState
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.grouped
import orrery.app.wakesOnTouch
import orrery.sync.Invitation
import orrery.sync.InvitationLink

/**
 * What an opened link leads to. Any app or web page can open one, so joining takes a tap, and what it would end is
 * said before.
 */
@Composable
fun InvitationPrompt(link: InvitationLink, standing: SharingState, onJoin: (Invitation) -> Unit, onClose: () -> Unit) =
    when (link) {
        is Invitation -> JoinPrompt(link.code.toString(), link.addresses, standing, { onJoin(link) }, onClose)

        InvitationLink.Newer -> Unusable(
            "This invitation was made by a newer Orrery. Update Orrery on this device.",
            onClose,
        )

        InvitationLink.Broken -> Unusable(
            "This link is no invitation Orrery can read. Use Join a game, with the address and the code.",
            onClose,
        )
    }

/** The question itself, also for what was typed while joining would end something. */
@Composable
fun JoinPrompt(
    code: String,
    addresses: List<String>,
    standing: SharingState,
    onJoin: () -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    modifier = Modifier.wakesOnTouch().grouped(),
    title = { Text("Join a shared game?") },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Code $code, at ${addresses.joinToString(" or ")}.")
            consequence(standing)?.let { Text(it) }
        }
    },
    confirmButton = { PrimaryButton("Join the game", onJoin) },
    dismissButton = { SecondaryButton("Not now", onClose) },
    // Material's own ground is the tone of the button beside the brass one.
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

@Composable
private fun Unusable(why: String, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    modifier = Modifier.wakesOnTouch().grouped(),
    title = { Text("Cannot join") },
    text = { Text(why) },
    confirmButton = { SecondaryButton("Close", onClose) },
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

/** What joining ends on this device; null when it ends nothing. */
private fun consequence(standing: SharingState) = when (standing) {
    is SharingState.Alone, is SharingState.Hosting ->
        "This device stops sharing its game. The game stays on it.".takeIf { standing.shares }

    SharingState.Joining -> "This device gives up the game it is joining now."

    is SharingState.Following -> "If this is another game, the one joined before stays on this device as it was."
}
