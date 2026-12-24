package orrery.app.ui.about

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SharingState
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.update.UpdateState

private const val LEGAL_NOTICE =
    "Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by " +
        "Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games."

@Composable
fun AboutScreen(
    appName: String,
    versionName: String,
    update: UpdateState,
    sharing: SharingState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onBack: () -> Unit,
    battleUnderWay: Boolean = false,
) = Window {
    Column(Modifier.safeDrawingPadding()) {
        TopBar("About", onBack)
        val act = nextAct(update, onCheck, onUpdate)
        Box(Modifier.weight(1f)) {
            ActionPane(
                dock = if (act != null) ({ Acts(null) { PrimaryButton(act.first, act.second) } }) else null,
            ) {
                val column = Modifier.widthIn(max = 640.dp)
                Section(appName, column) {
                    Padded {
                        Text("unofficial table companion", style = MaterialTheme.typography.titleMedium)
                        Paragraph("Version $versionName")
                        Paragraph(LEGAL_NOTICE)
                    }
                }
                Section("Updates", column) {
                    // Battles are not promised to the next version (docs/ARCHITECTURE.md).
                    if (battleUnderWay && update.release != null) {
                        Padded { Paragraph("A battle is under way. An update may not keep it.") }
                    }
                    Update(update, sharing, onCheck)
                }
            }
        }
    }
}

/** What the brass button does now; null while there is nothing to do. The smoke script in CI taps these labels. */
private fun nextAct(state: UpdateState, onCheck: () -> Unit, onUpdate: () -> Unit): Pair<String, () -> Unit>? =
    when (state) {
        is UpdateState.Available -> "Update to ${state.release.versionName}" to onUpdate

        is UpdateState.ReadyToInstall -> "Install ${state.release.versionName}" to onUpdate

        is UpdateState.Failed ->
            state.still?.let { nextAct(it, onCheck, onUpdate) }
                ?: ("Try again" to if (state.release == null) onCheck else onUpdate)

        UpdateState.Idle,
        UpdateState.Checking,
        UpdateState.UpToDate,
        is UpdateState.Downloading,
        is UpdateState.Installing,
        -> null
    }

/** How the update stands. The smoke script in CI finds these texts word for word. */
@Composable
private fun Update(state: UpdateState, sharing: SharingState, onCheck: () -> Unit) {
    when (state) {
        UpdateState.Idle -> CheckRow(onCheck)

        UpdateState.Checking -> Padded { Paragraph("Checking") }

        UpdateState.UpToDate -> {
            Padded { Paragraph("Up to date") }
            CheckRow(onCheck)
        }

        is UpdateState.Available -> {
            if (state.release.notes.isNotBlank()) Padded { Paragraph(state.release.notes) }
            CheckRow(onCheck)
        }

        is UpdateState.Downloading -> Padded { Paragraph("Downloading ${state.percent} %") }

        is UpdateState.ReadyToInstall -> {
            Padded {
                Paragraph("Ready to install")
                Paragraph("The app closes to install it.")
                Disconnects(sharing)
            }
            CheckRow(onCheck)
        }

        is UpdateState.Installing -> Padded {
            Paragraph("Installing")
            Paragraph("The app closes when this is done. Open it again to use the new version.")
        }

        is UpdateState.Failed -> {
            Padded {
                Paragraph(state.reason)
                if (state.still is UpdateState.ReadyToInstall) Disconnects(sharing)
            }
            // The release on offer may be the broken one, and a newer one out.
            if (state.release != null) CheckRow(onCheck)
        }
    }
}

/** What installing does to a game shared with other devices. Sharing goes on when the app is opened again. */
@Composable
private fun Disconnects(sharing: SharingState) {
    val words = when {
        sharing is SharingState.Hosting ->
            "This device shares a game. Installing disconnects the others until you open Orrery here again."

        sharing is SharingState.Following && sharing.connected ->
            "This device is in a shared game. Installing disconnects it until you open Orrery again."

        sharing.joining -> "This device is joining a game. Installing stops that."

        else -> return
    }
    Paragraph(words)
}

@Composable
private fun CheckRow(onCheck: () -> Unit) = ListRow("Check for updates", onCheck)

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}
