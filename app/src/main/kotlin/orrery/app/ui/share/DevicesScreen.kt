package orrery.app.ui.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.Claims
import orrery.app.SharingState
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.Section
import orrery.app.ui.design.TwoPanes
import orrery.app.update.LATEST_RELEASE_PAGE
import orrery.game.Seat
import orrery.game.SeatId
import orrery.sync.Invitation
import orrery.sync.JoinCode

/** A text column is no wider than this (R18 of docs/UX.md). */
internal val ColumnWidth = 640.dp

/**
 * How the open game stands to other devices, the one thing to do about it, and whose [seats] play on this one.
 * [onAllowCalls] leads to where Android lets the app call them; null when it does.
 */
@Composable
fun DevicesScreen(
    state: SharingState,
    onShare: () -> Unit,
    onStop: () -> Unit,
    onLeave: () -> Unit,
    onTakeOver: () -> Unit,
    onNewCode: () -> Unit,
    seats: List<Seat>,
    claims: Claims,
    onClaim: (Set<SeatId>) -> Unit,
    onAllowCalls: (() -> Unit)? = null,
) {
    // Joining is of a game that is not open yet, so this one is still alone.
    val alone = state is SharingState.Alone || state == SharingState.Joining
    // The download's code takes the whole screen: no camera can see it beside the code to join.
    var downloading by rememberSaveable { mutableStateOf(false) }
    if (downloading && state is SharingState.Hosting) {
        Download(onBack = { downloading = false })
        return
    }
    val scan = (state as? SharingState.Hosting)?.let { scanning(it) }
    val expanded = LocalExpanded.current
    val pane = @Composable {
        ActionPane(
            dock = if (alone) ({ Acts(null) { PrimaryButton("Share this game", onShare) } }) else null,
        ) {
            val column = Modifier.widthIn(max = ColumnWidth)
            val here = @Composable { SeatsHere(seats, claims, onClaim, column, onAllowCalls) }
            when (state) {
                is SharingState.Hosting -> Hosting(
                    state,
                    scan.takeUnless { expanded },
                    here,
                    onDownload = { downloading = true },
                    onStop,
                    onNewCode,
                    column,
                )

                is SharingState.Following -> Following(state, here, onLeave, onTakeOver, column)

                is SharingState.Alone, SharingState.Joining -> {
                    (state as? SharingState.Alone)?.problem?.let { Problem(it) }
                    Section(null, column) {
                        Padded { Paragraph("Everyone sees the same game on their own screen; a phone is optional.") }
                        if ((state as? SharingState.Alone)?.hosts == true) {
                            ListRow("Stop sharing", onStop, support = "It is not tried again")
                        }
                    }
                }
            }
        }
    }
    // Beside the rest on a tablet, so that all of the symbol is in sight without scrolling.
    if (scan == null) pane() else TwoPanes(side = scan, main = pane)
}

/** The QR code of the host's invitation; null when it has no address that a link may carry. */
private fun scanning(state: SharingState.Hosting): (@Composable () -> Unit)? {
    val invitation = JoinCode.parse(state.code)?.let { Invitation.of(state.addresses, it) } ?: return null
    return { Section("Scan to join") { Padded { QrPicture(invitation.link, "QR code to join this game") } } }
}

/** What the others scan or type, large enough to be read across the table. */
@Composable
private fun Hosting(
    state: SharingState.Hosting,
    scan: (@Composable () -> Unit)?,
    here: @Composable () -> Unit,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    onNewCode: () -> Unit,
    column: Modifier,
) {
    var renewing by remember { mutableStateOf(false) }
    if (renewing) {
        NewCodePrompt(
            onYes = {
                renewing = false
                onNewCode()
            },
            onNo = { renewing = false },
        )
    }
    if (state.addresses.isEmpty()) Problem("This device is on no network. Connect it to the others' Wi-Fi.")
    Section("Code", column) {
        Padded {
            Text(state.code, style = MaterialTheme.typography.displayLarge)
            Paragraph(connected(state))
            state.notice?.let { Paragraph(it) }
        }
    }
    scan?.invoke()
    if (state.addresses.isNotEmpty()) {
        Section("Address", column) {
            state.addresses.forEach { ListRow(it, onClick = null) }
        }
    }
    Section("How to join", column) {
        ListRow(
            "Orrery is not on their phone yet?",
            onDownload,
            support = LATEST_RELEASE_PAGE.removePrefix("https://"),
        )
        Padded {
            Paragraph("Install Orrery on the other device. Then point its camera at the QR code and open the link.")
            Paragraph("If the camera offers no link: Home, Join a game. Type an address from here and the code.")
            Paragraph("iPhones cannot join; this ${deviceWord()} is enough for the whole table.")
        }
    }
    here()
    Section(null, column) {
        ListRow("New code", { renewing = true }, support = "Shuts out who does not get it")
        ListRow("Stop sharing", onStop, support = "Disconnects the others until it is shared again")
    }
}

/** Where to get Orrery, for somebody who has none: the camera cannot open the invitation without it. */
@Composable
private fun Download(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ActionPane(dock = null) {
        Section("Download Orrery", Modifier.widthIn(max = ColumnWidth)) {
            Padded {
                Paragraph("This code downloads the app. It does not join the game.")
                QrPicture(LATEST_RELEASE_PAGE, "QR code to download Orrery")
                Paragraph(
                    "Android 12 or newer. Not in the app store: scan, download orrery.apk, open it. " +
                        "Then scan the code to join.",
                )
            }
            ListRow("Back to the code to join", onBack)
        }
    }
}

@Composable
private fun Following(
    state: SharingState.Following,
    here: @Composable () -> Unit,
    onLeave: () -> Unit,
    onTakeOver: () -> Unit,
    column: Modifier,
) {
    var leaving by remember { mutableStateOf(false) }
    if (leaving) {
        LeavePrompt(
            onYes = {
                leaving = false
                onLeave()
            },
            onNo = { leaving = false },
        )
    }
    state.problem?.let { Problem(it) }
    Section(null, column) {
        Padded {
            if (state.connected) {
                Paragraph("Connected")
            } else {
                Paragraph("Not connected")
                val again = if (state.trying) {
                    "It connects again by itself. If the other device has a new address or code"
                } else {
                    "To connect again"
                }
                Paragraph("The game shows as it was and takes no taps. $again: Home, Join a game.")
            }
        }
    }
    if (!state.unknown) here()
    Section(null, column) {
        if (state.offersTakeOver) {
            ListRow(TAKE_OVER, onTakeOver, support = "When the other device is not coming back")
        }
        ListRow("Leave", { leaving = true }, support = "The game stays on this device")
    }
}

private fun connected(state: SharingState.Hosting) = when {
    state.deserted -> "No device is connected. If the others play on, it is this one that is cut off."
    state.guests == 0 -> "No device connected yet"
    state.guests == 1 -> "1 device connected"
    else -> "${state.guests} devices connected"
}

@Composable
internal fun Paragraph(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)
