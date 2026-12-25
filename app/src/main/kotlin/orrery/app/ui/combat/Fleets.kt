package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.Key
import orrery.app.ui.design.NameSize
import orrery.app.ui.design.Section
import orrery.app.ui.design.touchTarget
import orrery.catalog.Catalog
import orrery.catalog.Dice
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Side
import orrery.combat.card
import orrery.combat.hitsOn
import orrery.combat.most
import orrery.combat.takesPart

private val CountWidth = 44.dp

/** Less than this and the longest unit names can no longer be read beside the steppers. */
private val NameWidth = 64.dp

/** Narrow, so that the longest unit name keeps its size on a phone. */
private val UnitGap = 4.dp

/** Every type, from the heaviest ship to the structures. */
internal val UNIT_ROWS = listOf(
    UnitType.Flagship, UnitType.WarSun, UnitType.Dreadnought, UnitType.Carrier, UnitType.Cruiser, UnitType.Destroyer,
    UnitType.Fighter, UnitType.Mech, UnitType.Infantry, UnitType.Pds, UnitType.SpaceDock,
)

/** One row per kind of unit, one stepper per side. */
@Composable
internal fun Fleets(catalog: Catalog, matchup: Matchup, onChange: (Matchup) -> Unit) = Section("Units") {
    val targets = touchTarget()
    // Less in from the edges than a row: the two steppers leave the names little width.
    BoxWithConstraints(Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) {
        // Where that is too little for a name, it stands above its steppers.
        val narrow = maxWidth - (targets * 2 + CountWidth + UnitGap) * 2 < NameWidth
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(UnitGap)) {
                Spacer(Modifier.weight(1f))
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
                    if (narrow) UnitName(type)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(UnitGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!narrow) UnitName(type, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                        cards.forEach { (side, card) ->
                            val party = matchup.party(side)
                            if (card != null) {
                                CombatStepper(
                                    name = "${side.label} ${type.label}",
                                    value = "${party.count(type)}",
                                    canLower = party.count(type) > 0,
                                    canRaise = party.count(type) < type.most,
                                    onStep = { onChange(matchup.with(side, party.with(type, party.count(type) + it))) },
                                    note = catalog.dice(matchup, side, card),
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
}

@Composable
private fun UnitName(type: UnitType, modifier: Modifier = Modifier) = Text(
    type.label,
    modifier,
    // "Dreadnought" shrinks, and "War sun" takes two lines, rather than break when the system text is large.
    autoSize = NameSize(14.sp),
    maxLines = 2,
    style = MaterialTheme.typography.titleSmall,
)

/** The kind of unit that every faction has its own version of and that has no generic one. */
private val Battlefield.factionUnit get() = if (this == Battlefield.Space) UnitType.Flagship else UnitType.Mech

/** What the unit rolls here: its combat dice if it fights, otherwise its ability, with what [side] always adds. */
private fun Catalog.dice(matchup: Matchup, side: Side, card: UnitProfile): String {
    val space = matchup.field == Battlefield.Space
    val fights = if (space) card.isShip else card.isGroundForce
    if (fights) {
        val needs = hitsOn(matchup, side, card, RollType.Combat)
        return when (val dice = card.combat?.dice) {
            null -> ""
            is Dice.Fixed -> dice(dice.count, needs)
            Dice.PerOpponentNonFighterShip -> "?×$needs+"
        }
    }
    val bombards = card.abilities.bombardment.takeIf { card.isShip }
    val roll = bombards ?: card.abilities.spaceCannon ?: return ""
    val kind = if (bombards != null) RollType.Bombardment else RollType.SpaceCannon
    return dice(roll.dice, hitsOn(matchup, side, card, kind))
}

internal fun dice(count: Int, hitsOn: Int?) = if (count == 1) "$hitsOn+" else "$count×$hitsOn+"

/** [name] tells the two keys apart for a screen reader. [note] stands small under the value. */
@Composable
internal fun CombatStepper(
    name: String,
    value: String,
    canLower: Boolean = true,
    canRaise: Boolean = true,
    onStep: (Int) -> Unit,
    note: String = "",
    valueWidth: Dp = CountWidth,
) {
    val key = Modifier.size(touchTarget())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Key("−", { onStep(-1) }, key, canLower, "Fewer: $name")
        Column(Modifier.width(valueWidth), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            if (note.isNotEmpty()) {
                // Several dice are each unit's own, however many the count above says.
                val dice = note.substringBefore('×', "").toIntOrNull()
                val said = dice?.let { "$it dice each, ${note.substringAfter('×')}" }
                // One line, but with large text "each" takes a second one rather than run out.
                val lines = if (LocalDensity.current.fontScale > 1f) 2 else 1
                Text(
                    if (dice == null) note else "$note each",
                    if (said == null) Modifier else Modifier.semantics { contentDescription = said },
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
                    softWrap = lines > 1,
                    maxLines = lines,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Key("+", { onStep(1) }, key, canRaise, "More: $name")
    }
}
