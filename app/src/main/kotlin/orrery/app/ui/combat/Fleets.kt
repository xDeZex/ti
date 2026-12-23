package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.catalog.Catalog
import orrery.catalog.Dice
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Side
import orrery.combat.card
import orrery.combat.takesPart

private val CountWidth = 44.dp

/** Every type, from the heaviest ship to the structures. */
internal val UNIT_ROWS = listOf(
    UnitType.Flagship, UnitType.WarSun, UnitType.Dreadnought, UnitType.Carrier, UnitType.Cruiser, UnitType.Destroyer,
    UnitType.Fighter, UnitType.Mech, UnitType.Infantry, UnitType.Pds, UnitType.SpaceDock,
)

@Composable
internal fun Header(matchup: Matchup, targets: Dp, onChange: (Matchup) -> Unit, onBack: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tall = Modifier.sizeIn(minWidth = targets, minHeight = targets)
        if (onBack != null) {
            TextButton(onBack, tall) { Text("Back", color = MaterialTheme.colorScheme.onSurface) }
        }
        Battlefield.entries.forEach { field ->
            Choice(field.label, field.label, matchup.field == field, tall) { onChange(matchup.copy(field = field)) }
        }
        Text("", Modifier.weight(1f))
        TextButton({ onChange(matchup.swapped()) }, tall) {
            Text("Swap sides", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** One row per kind of unit, one stepper per side. */
@Composable
internal fun Fleets(catalog: Catalog, matchup: Matchup, targets: Dp, onChange: (Matchup) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Text("", Modifier.weight(1f))
            Side.entries.forEach {
                Text(
                    it.label,
                    Modifier.width(targets * 2 + CountWidth),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        UNIT_ROWS.forEach { type ->
            val cards = Side.entries.associateWith { side ->
                catalog.card(matchup.party(side), type, matchup.field)
                    ?.takeIf { catalog.takesPart(it, matchup.field, side) }
            }
            val needsFaction = type == matchup.field.factionUnit
            if (needsFaction || cards.values.any { it != null }) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        type.label,
                        Modifier.weight(1f),
                        // "Dreadnought" shrinks rather than breaks when the system text is large.
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp),
                        maxLines = 1,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    cards.forEach { (side, card) ->
                        val party = matchup.party(side)
                        if (card != null) {
                            Stepper(
                                name = "${side.label} ${type.label}",
                                value = "${party.count(type)}",
                                targets = targets,
                                canLower = party.count(type) > 0,
                                onStep = { onChange(matchup.with(side, party.with(type, party.count(type) + it))) },
                                note = card.dice(matchup.field),
                            )
                        } else {
                            Text(
                                if (needsFaction) "Choose a faction" else "",
                                Modifier.width(targets * 2 + CountWidth),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The kind of unit that every faction has its own version of and that has no generic one. */
private val Battlefield.factionUnit get() = if (this == Battlefield.Space) UnitType.Flagship else UnitType.Mech

/** What the unit rolls here: its combat dice if it fights, otherwise its ability. */
private fun UnitProfile.dice(field: Battlefield): String {
    val fights = if (field == Battlefield.Space) isShip else isGroundForce
    if (fights) {
        return when (val dice = combat?.dice) {
            null -> ""
            is Dice.Fixed -> dice(dice.count, combat?.hitsOn)
            Dice.PerOpponentNonFighterShip -> "?×${combat?.hitsOn}+"
        }
    }
    val roll = abilities.bombardment.takeIf { isShip } ?: abilities.spaceCannon ?: return ""
    return dice(roll.dice, roll.hitsOn)
}

private fun dice(count: Int, hitsOn: Int?) = if (count == 1) "$hitsOn+" else "$count×$hitsOn+"

/** [name] tells the two buttons apart for a screen reader. [note] stands small under the value. */
@Composable
internal fun Stepper(
    name: String,
    value: String,
    targets: Dp,
    canLower: Boolean = true,
    onStep: (Int) -> Unit,
    note: String = "",
    valueWidth: Dp = CountWidth,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Step("−", "Fewer: $name", targets, canLower) { onStep(-1) }
        Column(Modifier.width(valueWidth), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
        }
        Step("+", "More: $name", targets) { onStep(1) }
    }
}

@Composable
private fun Step(sign: String, description: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        Modifier.size(size).semantics { contentDescription = description },
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
    ) { Text(sign, style = MaterialTheme.typography.titleLarge) }
}
