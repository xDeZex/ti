package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.FactionId

/**
 * The name of the faction a component belongs to. The Keleres components belong to no single faction item: their
 * owner's name is what the names of the variants share.
 */
internal fun Catalog.ownerName(id: FactionId): String = factions.firstOrNull { it.id == id }?.name
    ?: factions.first { it.componentOwner == id }.name.substringBefore(" - ")
