package orrery.app.ui.galaxy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kotlin.math.abs
import kotlin.math.sqrt
import orrery.app.ui.design.SeatGlyph
import orrery.catalog.SystemType
import orrery.galaxy.Atlas
import orrery.galaxy.GalaxyMap
import orrery.galaxy.Space
import orrery.galaxy.Tile
import orrery.galaxy.seatAt
import orrery.game.Seat

private val Sqrt3 = sqrt(3f)

/** Below this centre-to-corner radius planet names are too small to read and are left out. */
private val NamesFrom = 28.dp

private object HexShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(0f, height / 2)
            lineTo(width / 4, 0f)
            lineTo(width * 3 / 4, 0f)
            lineTo(width, height / 2)
            lineTo(width * 3 / 4, height)
            lineTo(width / 4, height)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * The map as large as the width and [maxHeight] allow, its centre in the middle. A hex with a known tile
 * can be tapped; [selected] is the board position that is marked. [homes] says who sits at which home, by its number.
 */
@Composable
internal fun HexMap(
    map: GalaxyMap,
    atlas: Atlas,
    selected: Int?,
    onSelect: (Int) -> Unit,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    homes: Map<Int, Seat> = emptyMap(),
) {
    // Offsets of the hex centres from the middle, in radii.
    val across = { space: Space -> 1.5f * space.hex.q }
    val down = { space: Space -> Sqrt3 * (space.hex.r + space.hex.q / 2f) }
    val columns = 2 * map.spaces.maxOf { abs(across(it)) } + 2
    val rows = 2 * map.spaces.maxOf { abs(down(it)) } + Sqrt3

    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val radius = min(maxWidth / columns, maxHeight / rows)
        Box(Modifier.size(radius * columns, radius * rows)) {
            map.spaces.forEach { space ->
                val seat = map.seatAt(space.index, atlas)
                HexSpace(
                    space,
                    tile = space.tile?.let { atlas[it] },
                    seat = seat,
                    player = homes[seat],
                    radius = radius,
                    selected = space.index == selected,
                    onSelect = { onSelect(space.index) },
                    modifier = Modifier.offset(
                        x = radius * (columns / 2 - 1 + across(space)),
                        y = radius * ((rows - Sqrt3) / 2 + down(space)),
                    ),
                )
            }
        }
    }
}

@Composable
private fun HexSpace(
    space: Space,
    tile: Tile?,
    seat: Int?,
    player: Seat?,
    radius: Dp,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val id = space.tile
    val fill = when {
        id == null -> colors.surfaceContainer
        tile == null -> colors.error
        else -> typeColor(tile.type)
    }
    val ink = if (tile == null) colors.onError else Color.White
    val planets = tile?.let { it.planets + it.spaceStations }.orEmpty().map { it.name }
    val position = if (space.index == 0) "Centre" else "Ring ${space.hex.ring}, space ${space.index}"
    val home = seat?.let { "Home $it" }
    val system = when {
        id == null -> if (home == null) "empty or home place" else null
        tile == null -> "tile $id, not in the catalog"
        else -> (listOfNotNull("tile $id", back(tile)) + features(tile) + planets).joinToString()
    }
    val content = listOfNotNull(home, player?.name, system).joinToString()

    // A panel that opens may cover the tapped hex; scroll it back once the new layout is in place.
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        if (selected) {
            withFrameNanos {}
            inView.bringIntoView()
        }
    }
    // Clipped first, so that a tap in a corner goes to the neighbour drawn there.
    val tap = if (tile == null) {
        Modifier
    } else {
        Modifier.clickable(interactionSource = null, indication = null, onClick = onSelect)
    }
    val mark = if (selected) {
        // White inside, against the tile, which by day is as dark as the outer ring.
        val ring = max(3.dp, radius / 8)
        Modifier.border(ring / 2, colors.onBackground, HexShape).border(ring, Color.White, HexShape)
    } else {
        Modifier.border(1.dp, colors.background, HexShape)
    }

    Column(
        modifier
            .size(radius * 2, radius * Sqrt3)
            .bringIntoViewRequester(inView)
            .clip(HexShape)
            .then(tap)
            .background(fill)
            .then(mark)
            .clearAndSetSemantics {
                contentDescription = "$position: $content"
                if (tile != null) {
                    role = Role.Button
                    if (selected) this.selected = true
                    onClick {
                        onSelect()
                        true
                    }
                }
            }
            .padding(horizontal = radius / 8),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val written = if (id == null) colors.onSurface else ink
        if (player != null) {
            // Who lives here matters more than the planets, which the tile's details name.
            SeatGlyph(player.color, Modifier.size(min(radius * 0.5f, 28.dp)))
            Label(player.name, min(radius * 0.3f, 16.dp), written)
        } else {
            home?.let { Label(it, min(radius * 0.3f, 16.dp), written) }
        }
        if (id != null) {
            Label(if (tile == null) "$id ?" else id, min(radius * 0.32f, 18.dp), ink)
            if (radius >= NamesFrom && player == null) planets.forEach { Label(it, min(radius * 0.24f, 14.dp), ink) }
        }
    }
}

/** The colour of a tile's back; the special systems are told by their planets. */
private fun back(tile: Tile): String? =
    typeName(tile.type).takeIf { tile.type in setOf(SystemType.Blue, SystemType.Red, SystemType.Green) }

/** The anomalies and wormholes of [tile], which the map shows only by its colour and its details. */
private fun features(tile: Tile): List<String> = tile.system.anomalies.map { words(it.name) } +
    tile.system.wormholes.map { "${words(it.name).lowercase()} wormhole" }

/** Text sized with the hex it sits in, so the system's font scale cannot push it out. */
@Composable
private fun Label(text: String, height: Dp, color: Color) {
    val size = with(LocalDensity.current) { height.toSp() }
    Text(
        text,
        color = color,
        fontSize = size,
        lineHeight = size * 1.2f,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Our own flat colours, each dark enough for white text in both themes. */
private fun typeColor(type: SystemType): Color = when (type) {
    SystemType.Blue -> Color(0xFF1E4E79)
    SystemType.Red -> Color(0xFF7A2E2E)
    SystemType.Green -> Color(0xFF2F5D3A)
    SystemType.Mecatol -> Color(0xFF735410)
    SystemType.Nexus -> Color(0xFF4B3A75)
    SystemType.Hyperlane -> Color(0xFF3F4650)
    else -> Color(0xFF5A4636)
}
