package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.Relic
import orrery.catalog.RelicUse

internal fun Catalog.relicEntries(): List<Entry> = relics.map { relic ->
    Entry(
        kind = EntryKind.Relic,
        id = relic.id.value,
        title = relic.name,
        subtitle = "Relic" + if (relic.current) "" else ", earlier printing",
        box = relic.box,
        details =
            listOfNotNull(
                Section(null, listOf(relic.summary)),
                Section("How it is used", relic.use.map { it.label() }),
                pointsSection(relic.vpSourceId),
                Section("Good to know", relic.facts()),
            ),
        older = !relic.current,
    )
}

private fun RelicUse.label() = when (this) {
    RelicUse.Exhaust -> "Exhaust it; usable again once readied"
    RelicUse.Purge -> "Purge it; the relic is spent"
    RelicUse.Passive -> "Passive; applies while you hold it"
    RelicUse.OnGain -> "Takes effect when you gain it"
    RelicUse.Attach -> "Attach it to a planet; it stays there"
}

private fun Relic.facts() = listOfNotNull(
    "Matters in combat".takeIf { affectsCombat },
    if (tradable) "Can be traded" else "Cannot be traded",
    if (requiresPok) "Needs Prophecy of Kings" else "Also in a base game with Thunder's Edge",
)
