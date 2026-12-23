package orrery.catalog.reference

import orrery.catalog.Agenda
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaRedraw
import orrery.catalog.AgendaType
import orrery.catalog.Catalog
import orrery.catalog.LawPlacement
import orrery.catalog.PlanetExclusion
import orrery.catalog.PlanetTrait

internal fun Catalog.agendaEntries(): List<Entry> = agendas.map { agenda ->
    val older = !agenda.current || agenda.supersededBy != null
    val type = agenda.type.label()
    Entry(
        kind = EntryKind.Agenda,
        id = agenda.id.value,
        title = agenda.name,
        subtitle =
            "$type, ${agenda.vote().replaceFirstChar { it.lowercase() }}" +
                if (older) ", earlier printing" else "",
        box = agenda.box,
        details =
            listOfNotNull(
                Section(null, listOf(agenda.summary)),
                Section("Vote", listOfNotNull(type, agenda.vote(), agenda.redraw())),
                agenda.lawPlacement?.let { Section("If it passes", listOf(it.label())) },
                pointsSection(agenda.vpSourceId),
                Section("Prophecy of Kings", listOf("Removed from the deck when Prophecy of Kings is in play"))
                    .takeIf { agenda.removedWithPok },
            ),
        older = older,
    )
}

private fun AgendaType.label() = when (this) {
    AgendaType.Law -> "Law"
    AgendaType.Directive -> "Directive"
}

private fun Agenda.vote() = when (outcome) {
    AgendaOutcome.ForAgainst -> "Vote For or Against"
    AgendaOutcome.ElectPlayer -> "Elect a player"
    AgendaOutcome.ElectPlanet -> electPlanet()
    AgendaOutcome.ElectSecretObjective -> "Elect a scored secret objective"
    AgendaOutcome.ElectLaw -> "Elect a law in play"
    AgendaOutcome.ElectStrategyCard -> "Elect a strategy card"
    AgendaOutcome.HiddenAgenda -> "Vote on the hidden next agenda"
}

private fun Agenda.electPlanet(): String {
    val planet =
        when (planetTrait) {
            null -> "a planet"
            PlanetTrait.Cultural -> "a cultural planet"
            PlanetTrait.Hazardous -> "a hazardous planet"
            PlanetTrait.Industrial -> "an industrial planet"
        }
    val excluded =
        planetExcludes.map {
            when (it) {
                PlanetExclusion.HomeSystem -> "home systems"
                PlanetExclusion.MecatolRex -> "Mecatol Rex"
            }
        }
    return "Elect $planet" + if (excluded.isEmpty()) "" else " (not ${excluded.joinToString(" or ")})"
}

private fun Agenda.redraw() = when (redrawIf) {
    null -> null
    AgendaRedraw.NoLawsInPlay -> "Discarded and replaced if no law is in play"
    AgendaRedraw.NoScoredSecrets -> "Discarded and replaced if no secret objective has been scored"
}

private fun LawPlacement.label() = when (this) {
    LawPlacement.Planet -> "The law is attached to the elected planet"
    LawPlacement.Player -> "The elected player keeps the law"
    LawPlacement.Common -> "The law stays in play for everyone"
}
