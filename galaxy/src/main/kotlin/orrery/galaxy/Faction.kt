package orrery.galaxy

import orrery.catalog.Box
import orrery.catalog.Faction as CatalogFaction

/**
 * A faction a draft can offer. [homeTile] is the tile that goes on its home place and [asideTile] the one
 * that lies beside the board, if it has one. A faction without a [homeTile] takes the home of one of
 * [borrowsFrom] that nobody else plays.
 */
data class Faction(
    val id: String,
    val name: String,
    val box: Box,
    val homeTile: String?,
    val asideTile: String? = null,
    val borrowsFrom: List<String> = emptyList(),
) {
    /** The name as an index lists it, without the article. */
    internal val sortName: String get() = name.removePrefix("The ")
}

/** Every faction that can be chosen at setup. The variants the catalog gives of one faction are one here. */
internal fun draftFactions(factions: List<CatalogFaction>): List<Faction> = factions
    .filter { it.selectable }
    .groupBy { it.variantOf ?: it.id }
    .map { (id, variants) ->
        val first = variants.first()
        if (first.variantOf == null) {
            val home = first.homeSystemTileId.value
            val board = first.mapTileId?.value ?: home
            Faction(id.value, first.name, first.box, board, home.takeIf { it != board })
        } else {
            val lenders = variants.mapNotNull { it.excludesFaction?.value }
            Faction(id.value, first.name.substringBefore(" - "), first.box, null, borrowsFrom = lenders)
        }
    }
