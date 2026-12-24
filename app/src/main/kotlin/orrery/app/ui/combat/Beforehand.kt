package orrery.app.ui.combat

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.SwitchRow
import orrery.catalog.Catalog
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Cargo
import orrery.combat.MOST_AT_ONCE
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.card
import orrery.combat.mostDamaged

// What a battle can begin with beside its ships. Nobody has to say any of it.

/** How many of each kind come in damaged: never more than there are, or than can sustain. */
private fun Catalog.damaged(party: Party): Map<UnitType, Int> = party.damaged
    .mapValues { (type, count) -> minOf(count, mostDamaged(party, type, Battlefield.Space)) }.filterValues { it > 0 }

/** Whether a ship comes in damaged, which the odds know nothing of. */
internal fun Catalog.hasDamage(matchup: Matchup): Boolean =
    matchup.field == Battlefield.Space && Side.entries.any { damaged(matchup.party(it)).isNotEmpty() }

/** Damaged ships and cargo, behind one row that says what was entered. */
@Composable
internal fun Beforehand(catalog: Catalog, matchup: Matchup, onChange: (Matchup) -> Unit) {
    if (matchup.field != Battlefield.Space) return
    var open by remember { mutableStateOf(false) }
    Section("Before a battle") {
        ListRow(
            "Damaged ships and cargo",
            { open = !open },
            support = Side.entries.mapNotNull { side ->
                catalog.entered(matchup.party(side))?.let { "${side.label}: $it" }
            }
                .joinToString("\n").ifEmpty { "Optional. Ships begin whole." },
            trailing = { Icon(OrreryIcons.ChevronDown, contentDescription = null, Modifier.size(20.dp)) },
        )
        if (open) {
            Side.entries.forEach { side ->
                BeforehandOf(catalog, side, matchup.party(side)) { onChange(matchup.with(side, it)) }
            }
        }
    }
}

/** What was said of [party], or null for nothing. */
private fun Catalog.entered(party: Party): String? {
    val damaged = damaged(party).map { (type, count) -> "$count ${type(party, type).name} damaged" }
    val cargo = party.cargo?.let { cargo ->
        listOfNotNull(
            "${cargo.infantry} infantry".takeIf { cargo.infantry > 0 },
            (
                if (cargo.mechs ==
                    1
                ) {
                    "1 mech"
                } else {
                    "${cargo.mechs} mechs"
                }
                ).takeIf { cargo.mechs > 0 && party.faction != null },
            "space dock".takeIf { cargo.spaceDock },
        ).ifEmpty { listOf("no cargo") }
    }.orEmpty()
    return (damaged + cargo).joinToString().ifEmpty { null }
}

private fun Catalog.type(party: Party, type: UnitType): UnitProfile = checkNotNull(card(party, type, Battlefield.Space))

@Composable
private fun BeforehandOf(catalog: Catalog, side: Side, party: Party, onChange: (Party) -> Unit) {
    Padded { Text(side.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
    val hurt = catalog.damaged(party)
    UNIT_ROWS.forEach { type ->
        val most = catalog.mostDamaged(party, type, Battlefield.Space)
        if (most > 0) {
            val ship = catalog.type(party, type).name
            Stepper(
                "$ship, damaged",
                hurt[type] ?: 0,
                { onChange(party.copy(damaged = hurt + (type to it))) },
                0..most,
                name = "${side.label} $ship damaged",
            )
        }
    }
    val cargo = party.cargo
    SwitchRow(
        "${side.label}'s cargo is known",
        cargo != null,
        { onChange(party.copy(cargo = if (it) Cargo() else null)) },
        support = "The end then says what has no room",
    )
    if (cargo != null) CargoRows(catalog, side, party, cargo, onChange)
}

@Composable
private fun CargoRows(catalog: Catalog, side: Side, party: Party, cargo: Cargo, onChange: (Party) -> Unit) {
    val change = { it: Cargo -> onChange(party.copy(cargo = it)) }
    Stepper(
        "Infantry on board",
        cargo.infantry,
        { change(cargo.copy(infantry = it)) },
        0..MOST_AT_ONCE,
        name = "${side.label} infantry on board",
    )
    // Every faction has mechs of its own, and there are no others.
    if (party.faction != null) {
        Stepper(
            "Mechs on board",
            cargo.mechs,
            { change(cargo.copy(mechs = it)) },
            0..MOST_AT_ONCE,
            name = "${side.label} mechs on board",
        )
    }
    SwitchRow("${side.label}'s space dock is here", cargo.spaceDock, { change(cargo.copy(spaceDock = it)) })
    if (cargo.spaceDock && catalog.dockUpgradeMatters(party)) {
        val dock = UnitType.SpaceDock
        SwitchRow("${side.label}'s dock is Space Dock II", dock in party.upgraded, { on ->
            onChange(party.copy(upgraded = if (on) party.upgraded + dock else party.upgraded - dock))
        })
    }
}

/** Whether an upgraded space dock carries more, or goes along. */
private fun Catalog.dockUpgradeMatters(party: Party): Boolean {
    val (plain, upgraded) = listOf(emptySet(), setOf(UnitType.SpaceDock)).map {
        card(party.copy(upgraded = it), UnitType.SpaceDock, Battlefield.Space)
    }
    return plain?.capacity != upgraded?.capacity || plain?.move != upgraded?.move
}
