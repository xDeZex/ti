package orrery.app.ui.galaxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.fieldColors
import orrery.app.ui.design.tappable
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.Faction
import orrery.galaxy.PLAYERS
import orrery.galaxy.Slice
import orrery.galaxy.factionsIn

private const val SEED_DIGITS = 9

/** Choose what to draft from. [preview] is what the shown settings deal, null when too many factions are banned. */
@Composable
internal fun DraftSetup(atlas: Atlas, state: DraftState, preview: Draft?, onState: (DraftState) -> Unit) {
    val settings = state.setup
    val onChange = { changed: DraftSettings -> onState(state.change(changed)) }
    val slices: @Composable () -> Unit = { if (preview != null) Slices(atlas, preview.slices) }
    val dock: (@Composable DockScope.() -> Unit)? = if (preview == null && !state.started) {
        null
    } else {
        { SetupActs(state, dealable = preview != null, onState) }
    }

    TwoPanes(side = slices) {
        ActionPane(dock, hint = if (preview == null) "Ban fewer: six factions are needed." else null) { expanded ->
            Boxes(settings, onChange)
            Players(settings, onChange)
            Factions(atlas, settings, onChange)
            Seed(settings.seed) { onChange(settings.copy(seed = it)) }
            if (!expanded) slices()
        }
    }
}

/** One brass button: on to the draft as it is, or a new deal with the way back beside it. */
@Composable
private fun DockScope.SetupActs(state: DraftState, dealable: Boolean, onState: (DraftState) -> Unit) {
    val start: @Composable () -> Unit = { PrimaryButton("Start draft", { onState(state.start()) }) }
    val back: @Composable () -> Unit = { SecondaryButton("Back to the draft", { onState(state.resume()) }) }
    when {
        !state.started -> Acts(null, start)
        !state.dealsAnew -> Acts(null) { PrimaryButton("Back to the draft", { onState(state.resume()) }) }
        dealable -> Acts(back, start)
        else -> Acts(null, back)
    }
}

@Composable
private fun Boxes(settings: DraftSettings, onChange: (DraftSettings) -> Unit) {
    val boxes = settings.boxes
    Section("Boxes") {
        SwitchRow("Prophecy of Kings", boxes.pok, { onChange(settings.copy(boxes = boxes.copy(pok = it))) })
        SwitchRow("Thunder's Edge", boxes.thundersEdge, {
            onChange(settings.copy(boxes = boxes.copy(thundersEdge = it)))
        })
    }
}

@Composable
private fun Players(settings: DraftSettings, onChange: (DraftSettings) -> Unit) = Section("Players") {
    Padded {
        repeat(PLAYERS) { player ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SeatGlyph(settings.seat(player).color)
                OutlinedTextField(
                    value = settings.names.getOrElse(player) { "" },
                    onValueChange = { name ->
                        val names = List(PLAYERS) { settings.names.getOrElse(it) { "" } }
                        onChange(settings.copy(names = names.toMutableList().also { it[player] = name }))
                    },
                    modifier = Modifier.weight(1f).tappable(),
                    label = { Text("Player ${player + 1}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = if (player == PLAYERS - 1) ImeAction.Done else ImeAction.Next,
                    ),
                    colors = fieldColors(),
                )
            }
        }
    }
}

/** How many factions are offered, and which never are. */
@Composable
private fun Factions(atlas: Atlas, settings: DraftSettings, onChange: (DraftSettings) -> Unit) {
    val inBoxes = atlas.factionsIn(settings.boxes)
    val banned = inBoxes.count { it.id in settings.bans }
    val available = inBoxes.size - banned
    val most = available.coerceAtLeast(PLAYERS)
    var open by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    Section("Factions") {
        Stepper(
            "Offered of $available",
            settings.poolSize.coerceIn(PLAYERS, most),
            { onChange(settings.copy(poolSize = it)) },
            PLAYERS..most,
        )
        ListRow("Banned factions", { open = !open }, support = if (banned == 0) "None" else "$banned banned")
        if (open) Bans(settings, inBoxes, onChange)
    }
}

@Composable
private fun Bans(settings: DraftSettings, factions: List<Faction>, onChange: (DraftSettings) -> Unit) = Padded {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        factions.forEach { faction ->
            val banned = faction.id in settings.bans
            ToggleChip(faction.name, banned) {
                val bans = if (banned) settings.bans - faction.id else settings.bans + faction.id
                onChange(settings.copy(bans = bans))
            }
        }
    }
}

@Composable
private fun Seed(seed: Long, onChange: (Long) -> Unit) =
    Section("Seed", action = { TextAction("New seed", { onChange(newSeed()) }) }) {
        Padded {
            OutlinedTextField(
                value = if (seed == 0L) "" else seed.toString(),
                onValueChange = { typed ->
                    onChange(typed.filter(Char::isDigit).take(SEED_DIGITS).toLongOrNull() ?: 0)
                },
                modifier = Modifier.fillMaxWidth().tappable(),
                label = { Text("Seed") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors(),
            )
        }
    }

@Composable
private fun Slices(atlas: Atlas, slices: List<Slice>) = Section("Slices") {
    slices.forEachIndexed { index, slice ->
        ListRow("Slice ${index + 1}", onClick = null, support = "${slice.sums()}\n${slice.contents(atlas)}")
    }
}

internal fun Slice.sums(): String = "Resources $resources · Influence $influence"

/** Its tiles, [apart] from each other: blue ones first, as the places on the map are another matter. */
internal fun Slice.contents(atlas: Atlas, apart: String = "\n"): String =
    tiles.mapNotNull { atlas[it] }.sortedBy { it.type }.joinToString(apart) { tile ->
        val planets = tile.planets.map { "${it.name} ${it.resources}/${it.influence}" }
        val rest = tile.system.wormholes.map { "${it.name.lowercase()} wormhole" } +
            tile.system.anomalies.map { words(it.name) }
        "${tile.id}: " + (planets + rest).joinToString().ifEmpty { "Empty space" }
    }
