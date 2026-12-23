package orrery.catalog.reference

import orrery.catalog.StrategyCard

internal fun StrategyCard.entry() = Entry(
    kind = EntryKind.StrategyCard,
    id = id.value,
    title = name,
    subtitle = "Strategy card $initiative" + if (current) "" else ", earlier printing",
    box = box,
    details = listOf(
        Section("Primary", primary),
        Section("Secondary", secondary),
    ),
    older = !current,
    order = initiative,
)
