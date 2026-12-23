package orrery.app.ui.combat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.dim
import orrery.app.ui.design.rowHeight
import orrery.app.ui.design.tappable
import orrery.app.ui.design.tile
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Fight
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.absorbed
import orrery.game.Seat

private const val HIGHEST_FACE = 10

/** How many ships have their place beside the name of their kind. */
private const val BESIDE = 3

/**
 * The ships of one [side]. While its owner is [losing] some, each is a thing to tap, and shows what would become of it.
 *
 * @param named whether it says whose they are; where the height is short, what stands above may have said it
 */
@Composable
internal fun Squads(
    fight: Fight,
    side: Side,
    faction: String?,
    player: Seat?,
    losing: Losing?,
    onLosing: (Losing) -> Unit,
    modifier: Modifier = Modifier,
    named: Boolean = true,
) = Section(side.label.takeIf { named }, modifier) {
    if (named && faction != null) Owner(faction, player)
    val dice = fight.dice(side)
    val low = LocalLow.current
    // Where the height is short, only what can be chosen has a place in it.
    val shown = fight.squads(side).filter { losing == null || !low || it.standing > 0 }
    shown.forEach { squad ->
        val needs = dice.filter { (card, _) -> card == squad.card }.map { (_, needs) -> needs }
        val row = Modifier.fillMaxWidth().heightIn(min = rowHeight()).padding(horizontal = 16.dp, vertical = 8.dp)
        if (losing == null || squad.standing == 0) {
            Column(row, Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                Kind(squad, needs)
                Pips(squad)
            }
        } else if (low) {
            // Beside the name if there is room, whatever the size of the text.
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Kind(squad, needs, Modifier.padding(end = 12.dp), MaterialTheme.typography.titleSmall)
                Ships(fight, side, squad, losing, onLosing)
            }
        } else if (squad.ships.size <= BESIDE) {
            Row(row, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Kind(squad, needs, Modifier.weight(1f))
                Ships(fight, side, squad, losing, onLosing)
            }
        } else {
            Column(row, Arrangement.spacedBy(8.dp)) {
                Kind(squad, needs)
                Ships(fight, side, squad, losing, onLosing)
            }
        }
    }
}

@Composable
private fun Owner(faction: String, player: Seat?) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    if (player != null) SeatGlyph(player.color, Modifier.size(20.dp))
    Text(listOfNotNull(player?.name, faction).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
}

/** What the ships of a [squad] are, and what each of their dice [needs]. */
@Composable
private fun Kind(
    squad: Squad,
    needs: List<Int>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val card = squad.card
    val colors = MaterialTheme.colorScheme
    val ink = if (squad.standing > 0) colors.onSurface else colors.dim
    Text(card.name, color = ink, style = style)
    val value = when {
        needs.isEmpty() -> null
        needs.first() > HIGHEST_FACE -> "cannot hit"
        else -> dice(needs.size / squad.standing, needs.first())
    }
    // A flagship's own name says little about what it is.
    val kind = card.type.label.takeIf { card.type == UnitType.Flagship }
    val said = listOfNotNull(kind, value).joinToString(" ")
    if (said.isNotEmpty()) Text(said, color = colors.dim, style = MaterialTheme.typography.bodyMedium)
}

/** One mark for each ship: whole is filled, damaged half, lost hollow with a cross. */
@Composable
private fun Pips(squad: Squad) {
    val said = listOfNotNull(
        "${squad.whole} whole",
        "${squad.damaged} damaged".takeIf { squad.damaged > 0 },
        "${squad.lost} lost".takeIf { squad.lost > 0 },
    ).joinToString()
    FlowRow(
        Modifier.semantics { contentDescription = "${squad.card.name}: $said" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        squad.ships.forEach { Pip(it.state, Modifier.size(14.dp)) }
    }
}

/**
 * The ships of a [squad] for their owner to say what becomes of each. One that takes hits has the outline and says how
 * many: a ship that is lost without sustaining takes one, and another that sustains first takes two.
 */
@Composable
private fun Ships(fight: Fight, side: Side, squad: Squad, losing: Losing, onLosing: (Losing) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    squad.ships.zip(squad.after(losing.losses).ships).forEachIndexed { index, (ship, then) ->
        if (ship.state == ShipState.Lost && LocalLow.current) return@forEachIndexed
        val fate = losing.fate(ship)
        val chosen = fate != Fate.Spared
        val next = losing.next(fight, ship)
        val able = fight.canSustain(ship)
        val hits = hitsText(fight.absorbed(side, fate.losses(ship)))
        val name = "${side.label} ${squad.card.name} ${index + 1}"
        val tile = if (ship.state == ShipState.Lost) {
            Modifier.clearAndSetSemantics { contentDescription = "$name: lost" }
        } else {
            Modifier.tile(chosen)
                .clickable(next != losing, next.fate(ship).act(able), Role.Button) { onLosing(next) }
                .semantics {
                    contentDescription = name
                    stateDescription = fate.said(able)?.let { "$it, takes $hits" } ?: ship.state.word
                    selected = chosen
                }
        }
        Column(
            Modifier.tappable().then(tile).padding(horizontal = 6.dp, vertical = 4.dp),
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pip(then.state, Modifier.size(20.dp))
                if (chosen) Text(hits, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (fate == Fate.Sustains) "sustains" else then.state.word, style = MaterialTheme.typography.bodySmall)
            // As wide as the widest it can say, so that a tap moves no ship.
            Row(Modifier.height(0.dp).alpha(0f).clearAndSetSemantics {}) {
                Spacer(Modifier.width(24.dp))
                Text(hitsText(2), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private val ShipState.word get() = name.lowercase()

/** In full, for who hears it. [able] is whether the ship could sustain. */
private fun Fate.said(able: Boolean): String? = when (this) {
    Fate.Spared -> null
    Fate.Sustains -> "sustains"
    Fate.SustainsAndLost -> "sustains and is lost"
    Fate.Lost -> if (able) "lost without sustaining" else "lost"
}

/** What a tap that leads here does. */
private fun Fate.act(able: Boolean): String = when (this) {
    Fate.Spared -> "spare it"
    Fate.Sustains -> "sustain a hit"
    Fate.SustainsAndLost -> "sustain a hit and lose it to another"
    Fate.Lost -> if (able) "lose it without sustaining" else "lose it"
}

@Composable
private fun Pip(state: ShipState, modifier: Modifier) {
    val left = when (state) {
        ShipState.Whole -> 1f
        ShipState.Damaged -> 0.5f
        ShipState.Lost -> 0f
    }
    val fill by animateFloatAsState(left, label = "ship")
    val colors = MaterialTheme.colorScheme
    val line = if (state == ShipState.Lost) colors.dim else colors.onSurface
    Canvas(modifier) {
        val width = size.width / PIP_LINE
        clipRect(right = size.width * fill) { drawCircle(colors.onSurface) }
        drawCircle(line, (size.width - width) / 2, style = Stroke(width))
        if (state == ShipState.Lost) {
            val near = size.width * CROSS
            val far = size.width - near
            drawLine(line, Offset(near, near), Offset(far, far), width)
            drawLine(line, Offset(near, far), Offset(far, near), width)
        }
    }
}

/** How many lines wide a ship's mark is, and where in it the cross begins. */
private const val PIP_LINE = 10
private const val CROSS = 0.32f
