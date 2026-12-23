package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.Objective

internal fun Catalog.objectiveEntries(): List<Entry> = objectives.map { it.entry() }

private fun Objective.entry(): Entry {
    val kindName =
        when (type) {
            Objective.Type.Public -> "Stage ${if (stage == 2) "II" else "I"} public objective"
            Objective.Type.Secret -> "Secret objective"
        }
    val points = if (vp == 1) "1 point" else "$vp points"
    val scored =
        when (phase) {
            Objective.ScoringPhase.Status -> "Scored in the status phase."
            Objective.ScoringPhase.Action -> "Scored during the action phase."
            Objective.ScoringPhase.Agenda -> "Scored during the agenda phase."
        }
    return Entry(
        kind = EntryKind.Objective,
        id = id.value,
        title = name,
        subtitle = "$kindName · $points",
        box = box,
        details =
            listOfNotNull(
                // The data's pointer to its own notes leads nowhere here.
                Section("Condition", listOf(condition.replace(" (see notes)", ""))),
                Section("Scoring", listOf("$kindName, worth $points.", scored)),
                revised?.let { Section("Printing", listOf("Reworded in ${it.label}.")) },
            ),
    )
}
