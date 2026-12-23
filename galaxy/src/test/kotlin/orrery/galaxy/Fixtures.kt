package orrery.galaxy

import kotlin.random.Random
import orrery.catalog.Catalog

internal val atlas = Atlas(Catalog.load())

internal val boxCombinations = listOf(true, false).flatMap { pok -> listOf(true, false).map { Boxes(pok, it) } }

/** A published preset map with its six home places left open. */
internal const val PRESET = "18,46,21,47,49,50,45,36,27,20,44,28,37,39,41,33,35,24,23,0,26,42,0,34,25," +
    "0,22,32,0,38,31,0,48,40,0,30,43"

/** Every pick the player whose turn it is may take. */
internal fun Draft.legal(): List<Pick> = (
    pool.flatMap { faction ->
        val lenders = lendersOf(faction)
        if (lenders.isEmpty()) listOf(FactionPick(faction.id)) else lenders.map { FactionPick(faction.id, it.id) }
    } + slices.indices.map(::SlicePick) + (1..6).map(::PositionPick)
    ).filter(::allows)

/** The draft picked to its end, each pick taken at random from the legal ones. */
internal fun Draft.finish(random: Random): Draft {
    var draft = this
    while (!draft.complete) draft = draft.pick(draft.legal().random(random))
    return draft
}
