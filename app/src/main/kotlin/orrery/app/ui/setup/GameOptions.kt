package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Segments
import orrery.app.ui.design.SwitchRow
import orrery.catalog.Box
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig

private val TARGETS = listOf(10, 14)

/** A label with its segments beside it, or below it where there is no room for both. */
@Composable
internal fun Setting(label: String, segments: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    Arrangement.SpaceBetween,
    Arrangement.spacedBy(4.dp),
) {
    Text(label, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMedium)
    segments()
}

/**
 * The target, the boxes and the way to the galactic events, before a game and during it; rows of a section. [onChange]
 * gets how the config of the moment is to be changed. Without the two the rows only say how things stand.
 */
@Composable
internal fun GameOptions(
    ruleset: Ruleset,
    onChange: (((RulesetConfig) -> RulesetConfig) -> Unit)?,
    onEvents: (() -> Unit)?,
) {
    val config = ruleset.config
    Setting("Points") {
        Segments(
            options = (TARGETS + config.vpTarget).distinct().sorted(),
            selected = config.vpTarget,
            label = { "$it" },
            onSelect = onChange?.let { change -> { target -> change { it.copy(vpTarget = target) } } },
            description = { "$it points" },
        )
    }
    val pok: ((Boolean) -> Unit)? = onChange?.let { change -> { on -> change { it.copy(pok = on) } } }
    val edge: ((Boolean) -> Unit)? = onChange?.let { change -> { on -> change { it.copy(thundersEdge = on) } } }
    SwitchRow(Box.ProphecyOfKings.label, config.pok, pok)
    SwitchRow(Box.ThundersEdge.label, config.thundersEdge, edge)
    if (config.thundersEdge) {
        val chosen = ruleset.galacticEventsInPlay().size
        val label = "Galactic events: ${if (chosen == 0) "none" else chosen}"
        ListRow(label, onEvents, trailing = onEvents?.let { { Chevron() } })
    }
}
