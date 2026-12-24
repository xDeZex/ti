package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Sheet
import orrery.catalog.StrategyCard

/** What a card does, in our words, for whoever asks before picking. */
@Composable
internal fun StrategyCardSheet(card: StrategyCard, onClose: () -> Unit) =
    Sheet("${card.initiative} ${card.name}", onClose, long = true) {
        listOf("Primary" to card.primary, "Secondary" to card.secondary).forEach { (title, lines) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
