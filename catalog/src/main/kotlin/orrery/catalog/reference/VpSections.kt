package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.VpSourceId
import orrery.catalog.VpValue

/** When a card's points come and whether they can be lost; null for a card without a scoring source. */
internal fun Catalog.pointsSection(id: VpSourceId?): Section? {
    val source = vpSources.firstOrNull { it.id == id } ?: return null
    val worth =
        when (val vp = source.vp) {
            is VpValue.Fixed -> if (vp.points == 0) null else "Worth ${vp.points} VP"
            is VpValue.Varies -> "Worth ${vp.rule} VP"
        }
    val lines =
        listOfNotNull(
            worth,
            "When: ${source.timing}",
            source.limit?.let { "Limit: $it" },
            "The point can be lost again".takeIf { source.losable },
        )
    return Section("Scoring", lines)
}
