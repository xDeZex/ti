package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.grouped
import orrery.app.ui.design.touchTarget
import orrery.app.wakesOnTouch
import orrery.catalog.Catalog
import orrery.catalog.label
import orrery.combat.Battlefield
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

/** Who fights on [side]: asked before the units, since the faction decides which there are. */
@Composable
internal fun SideSection(
    catalog: Catalog,
    matchup: Matchup,
    side: Side,
    onChange: (Matchup) -> Unit,
    game: GameState?,
    modifier: Modifier = Modifier,
) {
    val party = matchup.party(side)
    val change = { it: Party -> onChange(matchup.with(side, it)) }
    Section(side.label, modifier) {
        FighterRow(catalog, side, party, game, change)
    }
}

@Composable
internal fun Rounds(matchup: Matchup, onChange: (Matchup) -> Unit) = Section("Rounds") {
    val rounds = matchup.rounds
    Padded {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Stop after round", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            CombatStepper(
                name = "Rounds",
                value = rounds?.toString() ?: "never",
                canLower = rounds != null,
                // Below one round there is no limit.
                onStep = { onChange(matchup.copy(rounds = ((rounds ?: 0) + it).takeIf { next -> next > 0 })) },
                valueWidth = 72.dp,
            )
        }
    }
}

/** Upgrades and modifiers of one side. */
@Composable
internal fun SideOptions(
    catalog: Catalog,
    matchup: Matchup,
    side: Side,
    onChange: (Matchup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val party = matchup.party(side)
    val change = { it: Party -> onChange(matchup.with(side, it)) }
    val title = "${side.label} modifiers"
    // The chips of both sides read alike; the tag says whose they are.
    Section(title, modifier.testTag(title)) {
        Padded {
            // Beside each other the two sides leave no width for both on one line.
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Combat rolls", style = MaterialTheme.typography.titleMedium)
                CombatStepper(
                    name = "${side.label} combat rolls",
                    value = if (party.bonus > 0) "+${party.bonus}" else "${party.bonus}",
                    onStep = { change(party.copy(bonus = party.bonus + it)) },
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                @Composable
                fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
                    ToggleChip(label, on) { onChange(!on) }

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
                                modifiers = if (on) party.modifiers + choice.id else party.modifiers - choice.id,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Who fights on [side], in one row however many play: the units are what one came for. It opens the players of the
 * [game], and below them every faction.
 */
@Composable
private fun FighterRow(catalog: Catalog, side: Side, party: Party, game: GameState?, onChange: (Party) -> Unit) {
    val factions = remember(catalog) { catalog.combatFactions() }
    val player = game?.playerOf(party)
    val faction = factions[party.faction] ?: "Any faction"
    var open by remember { mutableStateOf(false) }
    Box {
        ListRow(
            player?.name ?: faction,
            { open = true },
            Modifier.semantics {
                contentDescription = "${side.label} faction"
                stateDescription = listOfNotNull(player?.name, faction).joinToString()
            },
            support = faction.takeIf { player != null },
            leading = player?.let { { SeatGlyph(it.color) } },
            trailing = { Chevron() },
        )
        DropdownMenu(open, onDismissRequest = { open = false }, Modifier.wakesOnTouch().grouped()) {
            game?.setup?.seats?.forEach { seat ->
                val theirs = party.playedBy(game, seat.id)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(seat.name)
                            factions[
                                theirs.faction.takeIf {
                                    theirs.player == null
                                },
                            ]?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    },
                    onClick = {
                        open = false
                        onChange(theirs)
                    },
                    Modifier.heightIn(min = touchTarget())
                        .semantics { contentDescription = "${side.label} is ${seat.name}" },
                    leadingIcon = { SeatGlyph(seat.color) },
                )
            }
            (listOf(null to "Any faction") + factions.toList()).forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        open = false
                        onChange(party.fielding(game, id))
                    },
                    Modifier.heightIn(min = touchTarget()),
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
    Section("How it is counted") {
        Padded {
            Text(
                "Units sustain first. Then fighters and infantry are lost, then the weakest dice; " +
                    "flagships and war suns last. Neutral units are lost in the order of their card. Nobody retreats." +
                    if (matchup.field == Battlefield.Space) {
                        " Every ship begins whole, and what the ships carry changes nothing."
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        ListRow(
            "Not counted: ${left.size} effects",
            { open = !open },
            trailing = { Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp)) },
        )
        if (open && left.isNotEmpty()) {
            Padded { left.forEach { Text("${it.name}: ${it.summary}", style = MaterialTheme.typography.bodySmall) } }
        }
    }
}
