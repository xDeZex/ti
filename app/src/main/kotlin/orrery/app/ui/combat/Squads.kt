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
import androidx.compose.ui.platform.LocalDensity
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
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Fight
import orrery.combat.Ship
import orrery.combat.ShipState
import orrery.combat.Side
import orrery.combat.Squad
import orrery.combat.absorbed
import orrery.game.Seat

private const val HIGHEST_FACE = 10

/** How many ships have their place beside the name of their kind, and how many where large text needs the width. */
private const val BESIDE = 3
private const val BESIDE_LARGE = 2
private const val LARGE = 1.15f

/**
 * The ships of one [side]. Those that have one of the [tiles] are things to tap, and show what would become of them.
 *
 * @param cargo whether the ground forces that the ships carry stand with them
 * @param guns the roll for which what helps from beside the fight stands with them, or null for none
 * @param title null where the height is short, and what stands above has said whose they are
 */
@Composable
internal fun Squads(
    fight: Fight,
    side: Side,
    faction: String?,
    player: Seat?,
    tiles: ShipTiles?,
    modifier: Modifier = Modifier,
    title: String? = side.label,
    cargo: Boolean = false,
    guns: RollType? = null,
) = Section(title, modifier) {
    if (title != null && faction != null) Owner(faction, player)
    val dice = fight.toRoll(side)
    val low = LocalLow.current
    val beside = if (LocalDensity.current.fontScale > LARGE) BESIDE_LARGE else BESIDE
    // Where the height is short, only what can be chosen has a place in it.
    val shown = (fight.squads(side) + if (cargo) fight.cargo(side) else emptyList())
        .filter { !low || tiles == null || it.ships.any { ship -> tiles(ship) != null } }
    shown.forEach { squad ->
        val needs = dice.filter { it.card == squad.card }.map { it.needs }
        val row = Modifier.fillMaxWidth().heightIn(min = rowHeight()).padding(horizontal = 16.dp, vertical = 8.dp)
        if (tiles == null || squad.ships.none { tiles(it) != null }) {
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
                Ships(side, squad, tiles)
            }
        } else if (squad.ships.size <= beside) {
            Row(row, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Kind(squad, needs, Modifier.weight(1f))
                Ships(side, squad, tiles)
            }
        } else {
            Column(row, Arrangement.spacedBy(8.dp)) {
                Kind(squad, needs)
                Ships(side, squad, tiles)
            }
        }
    }
    if (guns != null && !(low && tiles != null)) Guns(fight, side, guns)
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

        needs.all { it > HIGHEST_FACE } -> "cannot hit"

        needs.distinct().size == 1 && needs.size % squad.standing == 0 ->
            dice(needs.size / squad.standing, needs.first())

        // One of them has more dice than the others, or hits with less.
        else -> needs.groupingBy { it }.eachCount().map { (least, count) ->
            "${dice(count)} " + if (least > HIGHEST_FACE) "that cannot hit" else dice(1, least)
        }.joinToString()
    }
    // A flagship's own name says little about what it is.
    val kind = card.type.label.takeIf { card.type == UnitType.Flagship }
    val said = listOfNotNull(kind, value).joinToString(" ")
    if (said.isNotEmpty()) Text(said, color = colors.dim, style = MaterialTheme.typography.bodyMedium)
}

/** One mark for each ship: whole is filled, damaged half, lost hollow with a cross, removed with a bar. */
@Composable
private fun Pips(squad: Squad) {
    val said = listOfNotNull(
        "${squad.whole} whole",
        "${squad.damaged} damaged".takeIf { squad.damaged > 0 },
        "${squad.lost} lost".takeIf { squad.lost > 0 },
        "${squad.removed} removed".takeIf { squad.removed > 0 },
    ).joinToString()
    FlowRow(
        Modifier.semantics { contentDescription = "${squad.card.name}: $said" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        squad.ships.forEach { Pip(it.state, Modifier.size(14.dp)) }
    }
}

/** What a ship shows that can be tapped, and what the tap does; without [onTap] there is nothing more to choose. */
internal class ShipTile(
    val state: ShipState,
    val word: String,
    /** By now something is to happen to it. */
    val chosen: Boolean,
    /** Its state in full, for who hears it. */
    val said: String,
    val act: String,
    val note: String? = null,
    /** A word that a tap can bring and that is wider than those of every ship: there is room for it from the start. */
    val widest: String? = null,
    /** Whether it comes into sight once it is [chosen], because something could hide it. */
    val keep: Boolean = false,
    val onTap: (() -> Unit)?,
)

/** The tile of each ship, or null for one that there is nothing to choose about. */
internal typealias ShipTiles = (Ship) -> ShipTile?

/** The ships of a [squad] to choose from. One that something is to happen to has the outline. */
@Composable
private fun Ships(side: Side, squad: Squad, tiles: ShipTiles) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    squad.ships.forEach { ship ->
        val tile = tiles(ship)
        if (tile == null && LocalLow.current) return@forEach
        val name = "${side.label} ${squad.nameOf(ship)}"
        val ground = if (tile == null) {
            Modifier.clearAndSetSemantics { contentDescription = "$name: ${ship.state.word}" }
        } else {
            Modifier.tile(tile.chosen)
                .clickable(tile.onTap != null, tile.act, Role.Button) { tile.onTap?.invoke() }
                .semantics {
                    contentDescription = name
                    stateDescription = tile.said
                    selected = tile.chosen
                }
        }
        Column(
            Modifier.keptInSight(
                tile?.keep == true && tile.chosen,
            ).tappable().then(ground).padding(horizontal = 6.dp, vertical = 4.dp),
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pip(tile?.state ?: ship.state, Modifier.size(20.dp))
                if (tile?.note != null) Text(tile.note, style = MaterialTheme.typography.bodySmall)
            }
            Text(tile?.word ?: ship.state.word, style = MaterialTheme.typography.bodySmall)
            // As wide as the widest it can say, so that a tap moves no ship.
            Row(Modifier.height(0.dp).alpha(0f).clearAndSetSemantics {}) {
                Spacer(Modifier.width(24.dp))
                Text(hitsText(2), style = MaterialTheme.typography.bodySmall)
            }
            tile?.widest?.let {
                Text(
                    it,
                    Modifier.height(0.dp).alpha(0f).clearAndSetSemantics {},
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

internal val ShipState.word get() = name.lowercase()

@Composable
private fun Pip(state: ShipState, modifier: Modifier) {
    val left = when (state) {
        ShipState.Whole -> 1f
        ShipState.Damaged -> 0.5f
        ShipState.Lost, ShipState.Removed -> 0f
    }
    val fill by animateFloatAsState(left, label = "ship")
    val colors = MaterialTheme.colorScheme
    val gone = left == 0f
    val line = if (gone) colors.dim else colors.onSurface
    Canvas(modifier) {
        val width = size.width / PIP_LINE
        clipRect(right = size.width * fill) { drawCircle(colors.onSurface) }
        drawCircle(line, (size.width - width) / 2, style = Stroke(width))
        if (gone) {
            val near = size.width * CROSS
            val far = size.width - near
            if (state == ShipState.Removed) {
                drawLine(line, Offset(near, center.y), Offset(far, center.y), width)
            } else {
                drawLine(line, Offset(near, near), Offset(far, far), width)
                drawLine(line, Offset(near, far), Offset(far, near), width)
            }
        }
    }
}

/** How many lines wide a ship's mark is, and where in it the cross begins. */
private const val PIP_LINE = 10
private const val CROSS = 0.32f
