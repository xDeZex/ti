package orrery.app.ui.about

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.update.UpdateState

private const val LEGAL_NOTICE =
    "Orrery is an unofficial, fan-made, free tool. It is not affiliated with, endorsed or sponsored by " +
        "Fantasy Flight Games or Asmodee. Twilight Imperium is a trademark of Fantasy Flight Games."

@Composable
fun AboutScreen(
    appName: String,
    versionName: String,
    update: UpdateState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        QuietButton("Back", onBack)
        Text(appName, style = MaterialTheme.typography.displayMedium)
        Text("unofficial table companion", style = MaterialTheme.typography.titleMedium)
        Text("Version $versionName", style = MaterialTheme.typography.bodyLarge)
        Paragraph(LEGAL_NOTICE)
        Update(update, onCheck, onUpdate)
    }
}

/** The smoke script in CI finds these texts word for word. */
@Composable
private fun Update(state: UpdateState, onCheck: () -> Unit, onUpdate: () -> Unit) {
    when (state) {
        UpdateState.Idle -> QuietButton("Check for updates", onCheck)

        UpdateState.Checking -> Paragraph("Checking")

        UpdateState.UpToDate -> {
            Paragraph("Up to date")
            QuietButton("Check for updates", onCheck)
        }

        is UpdateState.Available -> {
            PrimaryButton("Update to ${state.release.versionName}", onUpdate)
            QuietButton("Check for updates", onCheck)
            if (state.release.notes.isNotBlank()) Paragraph(state.release.notes)
        }

        is UpdateState.Downloading -> Paragraph("Downloading ${state.percent} %")

        is UpdateState.ReadyToInstall -> {
            Paragraph("Ready to install")
            PrimaryButton("Install ${state.release.versionName}", onUpdate)
            QuietButton("Check for updates", onCheck)
            Paragraph("The app closes to install it.")
        }

        is UpdateState.Installing -> {
            Paragraph("Installing")
            Paragraph("The app closes when this is done. Open it again to use the new version.")
        }

        is UpdateState.Failed -> {
            Paragraph(state.reason)
            PrimaryButton("Try again", if (state.release == null) onCheck else onUpdate)
            // The release on offer may be the broken one, and a newer one out.
            if (state.release != null) QuietButton("Check for updates", onCheck)
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, Modifier.widthIn(max = 640.dp), style = MaterialTheme.typography.bodyLarge)
}
