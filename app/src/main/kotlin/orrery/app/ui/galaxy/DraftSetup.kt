package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.tappable
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.Faction
import orrery.galaxy.PLAYERS
import orrery.galaxy.factionsIn

private const val SEED_DIGITS = 9

/** Choose what to draft from. [draft] is what the settings deal, null when too many factions are banned. */
@Composable
internal fun DraftSetup(
    atlas: Atlas,
    settings: DraftSettings,
    draft: Draft?,
    expanded: Boolean,
    onBack: () -> Unit,
    onChange: (DraftSettings) -> Unit,
    onStart: () -> Unit,
) {
    val inBoxes = atlas.factionsIn(settings.boxes)
    val choices: @Composable () -> Unit = {
        QuietButton("Back", onBack)
        Heading("Draft")
        val boxes = settings.boxes
        BoxSwitch("Prophecy of Kings", boxes.pok) { onChange(settings.copy(boxes = boxes.copy(pok = it))) }
        BoxSwitch("Thunder's Edge", boxes.thundersEdge) {
            onChange(settings.copy(boxes = boxes.copy(thundersEdge = it)))
        }
        SeedInput(settings.seed, { onChange(settings.copy(seed = it)) }, { onChange(settings.copy(seed = newSeed())) })

        Heading("Players")
        repeat(PLAYERS) { player ->
            OutlinedTextField(
                value = settings.names.getOrElse(player) { "" },
                onValueChange = { name ->
                    val names = List(PLAYERS) { settings.names.getOrElse(it) { "" } }
                    onChange(settings.copy(names = names.toMutableList().also { it[player] = name }))
                },
                modifier = Modifier.fillMaxWidth().tappable(),
                label = { Text("Player ${player + 1}") },
                singleLine = true,
            )
        }

        Heading("Factions")
        PoolSize(settings, inBoxes.count { it.id !in settings.bans }, onChange)
        Bans(settings, inBoxes, onChange)
        if (draft == null) {
            Text("Ban fewer: six factions are needed.", color = MaterialTheme.colorScheme.error)
        } else {
            PrimaryButton("Start draft", onStart, Modifier.fillMaxWidth())
        }
    }
    val preview: @Composable () -> Unit = {
        if (draft != null) {
            Heading("Slices")
            draft.slices.forEachIndexed { index, slice -> SliceCard(atlas, index, slice) }
        }
    }
    Columns(expanded, choices, preview)
}

@Composable
private fun BoxSwitch(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().tappable(height = 56.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        // Brass is for the primary action, so the switch is drawn in the text colour.
        Switch(
            on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.onSurface, checkedThumbColor = colors.surface),
        )
    }
}

@Composable
private fun SeedInput(seed: Long, onChange: (Long) -> Unit, onNew: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = if (seed == 0L) "" else seed.toString(),
            onValueChange = { typed -> onChange(typed.filter(Char::isDigit).take(SEED_DIGITS).toLongOrNull() ?: 0) },
            modifier = Modifier.weight(1f).tappable(),
            label = { Text("Seed") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        QuietButton("New seed", onNew)
    }
}

/** How many of the [available] factions are offered. */
@Composable
private fun PoolSize(settings: DraftSettings, available: Int, onChange: (DraftSettings) -> Unit) {
    val most = available.coerceAtLeast(PLAYERS)
    Stepper(
        "Offered of $available",
        settings.poolSize.coerceIn(PLAYERS, most),
        { onChange(settings.copy(poolSize = it)) },
        PLAYERS..most,
    )
}

@Composable
private fun Bans(settings: DraftSettings, factions: List<Faction>, onChange: (DraftSettings) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val count = factions.count { it.id in settings.bans }
    QuietButton(if (open) "Done banning" else "Ban factions ($count banned)", { open = !open })
    if (!open) return
    val colors = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        factions.forEach { faction ->
            val banned = faction.id in settings.bans
            FilterChip(
                selected = banned,
                onClick = {
                    val bans = if (banned) settings.bans - faction.id else settings.bans + faction.id
                    onChange(settings.copy(bans = bans))
                },
                label = { Text(if (banned) "Banned: ${faction.name}" else faction.name) },
                modifier = Modifier.tappable(),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.onSurface,
                    selectedLabelColor = colors.surface,
                ),
            )
        }
    }
}
