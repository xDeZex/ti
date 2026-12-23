package orrery.app.ui.setup

import androidx.compose.runtime.Composable
import orrery.app.ui.design.QuietButton
import orrery.catalog.Box
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig

private val TARGETS = listOf(10, 14)

/**
 * The target, the boxes and the way to the galactic events, before a game and during it. [onChange] gets how the config
 * of the moment is to be changed.
 */
@Composable
internal fun GameOptions(ruleset: Ruleset, onChange: ((RulesetConfig) -> RulesetConfig) -> Unit, onEvents: () -> Unit) {
    val config = ruleset.config
    Chips {
        (TARGETS + config.vpTarget).distinct().sorted().forEach { target ->
            Chip("$target points", target == config.vpTarget) { onChange { it.copy(vpTarget = target) } }
        }
    }
    Chips {
        val pok = !config.pok
        Chip(Box.ProphecyOfKings.label, config.pok) { onChange { it.copy(pok = pok) } }
        val edge = !config.thundersEdge
        Chip(Box.ThundersEdge.label, config.thundersEdge) { onChange { it.copy(thundersEdge = edge) } }
    }
    if (config.thundersEdge) {
        val chosen = ruleset.galacticEventsInPlay().size
        QuietButton("Galactic events: ${if (chosen == 0) "none" else chosen}", onEvents)
    }
}
