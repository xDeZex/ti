package orrery.app.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.game.log.Advice

/** Why the table may not want this, with the way to do it all the same: the cardboard is the truth. */
@Composable
fun AdviceSheet(advice: List<Advice>, onAnyway: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
            Row(Modifier.align(Alignment.End), Arrangement.spacedBy(12.dp)) {
                QuietButton("Cancel", onCancel)
                PrimaryButton("Anyway", onAnyway)
            }
        }
    }
}
