package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.tappable
import orrery.catalog.Catalog
import orrery.catalog.FactionId
import orrery.catalog.label
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.canUpgrade
import orrery.combat.card
import orrery.combat.choices
import orrery.combat.combatFactions
import orrery.combat.isSpentInFirstRound
import orrery.combat.notModelled
import orrery.combat.takesPart
import orrery.game.log.GameState

@Composable
internal fun Rounds(matchup: Matchup, targets: Dp, onChange: (Matchup) -> Unit) {
    val rounds = matchup.rounds
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Stop after round", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Stepper(
            name = "Rounds",
            value = rounds?.toString() ?: "never",
            targets = targets,
            canLower = rounds != null,
            // Below one round there is no limit.
            onStep = { onChange(matchup.copy(rounds = ((rounds ?: 0) + it).takeIf { next -> next > 0 })) },
            valueWidth = 72.dp,
        )
    }
}

/** Faction, upgrades and modifiers of one side. */
@Composable
internal fun SideOptions(
    catalog: Catalog,
    matchup: Matchup,
    side: Side,
    targets: Dp,
    onChange: (Matchup) -> Unit,
    modifier: Modifier = Modifier,
    game: GameState? = null,
) {
    val party = matchup.party(side)
    val change = { it: Party -> onChange(matchup.with(side, it)) }
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(side.label, style = MaterialTheme.typography.titleLarge)
            if (game != null) SeatPicker(game, side, party, targets, change)
            FactionPicker(catalog, side, party.faction, targets) { change(party.copy(faction = it)) }
            // In a game on a tablet the two do not fit side by side.
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Combat rolls", style = MaterialTheme.typography.titleMedium)
                Stepper(
                    name = "${side.label} combat rolls",
                    value = if (party.bonus > 0) "+${party.bonus}" else "${party.bonus}",
                    targets = targets,
                    onStep = { change(party.copy(bonus = party.bonus + it)) },
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                @Composable
                fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
                    Choice(label, "${side.label}: $label", on, Modifier.heightIn(min = targets)) { onChange(!on) }

                Toggle("Reroll misses", party.reroll) { change(party.copy(reroll = it)) }
                UNIT_ROWS.filter { type ->
                    catalog.canUpgrade(party, type, matchup.field) &&
                        catalog.takesPart(checkNotNull(catalog.card(party, type, matchup.field)), matchup.field, side)
                }.forEach { type ->
                    Toggle("${type.label} II", type in party.upgraded) { on ->
                        change(party.copy(upgraded = if (on) party.upgraded + type else party.upgraded - type))
                    }
                }
                catalog.choices(matchup.field, side, party.faction).forEach { choice ->
                    val card = choice.name.substringBefore(" (")
                    val name = if (isSpentInFirstRound(choice)) "$card, round 1" else card
                    Toggle(name, choice.id in party.modifiers) { on ->
                        change(
                            party.copy(
                                modifiers = if (on) {
                                    party.modifiers + choice.id
                                } else {
                                    party.modifiers -
                                        choice.id
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** A chip that is on or off. On is the text colour, since brass is for the active seat and the primary action. */
@Composable
internal fun Choice(
    label: String,
    description: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = on,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = icon,
        modifier = modifier.semantics { contentDescription = description },
        colors = FilterChipDefaults.filterChipColors(
            labelColor = colors.onSurface,
            selectedContainerColor = colors.onSurface,
            selectedLabelColor = colors.surface,
        ),
    )
}

@Composable
private fun FactionPicker(
    catalog: Catalog,
    side: Side,
    chosen: FactionId?,
    height: Dp,
    onChoose: (FactionId?) -> Unit,
) {
    val factions = remember(catalog) { catalog.combatFactions() }
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            { open = true },
            Modifier.fillMaxWidth().heightIn(min = height).semantics {
                contentDescription = "${side.label} faction"
            },
        ) {
            Text(
                factions[chosen] ?: "Any faction",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            (listOf(null to "Any faction") + factions.toList()).forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        open = false
                        onChoose(id)
                    },
                )
            }
        }
    }
}

/** What the odds leave out, so nobody trusts them too far. */
@Composable
internal fun NotCounted(catalog: Catalog, matchup: Matchup) {
    val left = remember(catalog, matchup) { catalog.notModelled(matchup) }
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            "Units sustain first. Then fighters and infantry are lost, then the weakest dice; " +
                "flagships and war suns last. Nobody retreats.",
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton({ open = !open }, Modifier.tappable()) {
            Text("Not counted: ${left.size} effects", color = MaterialTheme.colorScheme.onSurface)
        }
        if (open) {
            left.forEach { Text("${it.name}: ${it.summary}", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
