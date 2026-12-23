package orrery.catalog.reference

import orrery.catalog.Catalog
import orrery.catalog.GalacticEvent

internal fun Catalog.galacticEventEntries(): List<Entry> = galacticEvents.map { event ->
    Entry(
        kind = EntryKind.GalacticEvent,
        id = event.id.value,
        title = event.name,
        subtitle = "Galactic event, complexity ${event.complexity}",
        box = event.box,
        details =
            listOfNotNull(
                Section(null, listOf(event.summary)),
                Section("Affects", listOf(event.affects.joinToString(", ") { it.label() }.capitalised())),
                event.effect?.let { Section("Changes to the rules", it.lines()) },
                pointsSection(event.vpSourceId),
                Section("Without Prophecy of Kings", listOf(event.withoutPok.label())),
                event.firstPrinted?.let { Section("First printed in", listOf(it.label)) },
            ),
    )
}

private fun String.capitalised() = replaceFirstChar { it.uppercase() }

private fun GalacticEvent.Area.label() = when (this) {
    GalacticEvent.Area.Agenda -> "agenda phase"
    GalacticEvent.Area.Cards -> "cards"
    GalacticEvent.Area.Combat -> "combat"
    GalacticEvent.Area.Economy -> "economy"
    GalacticEvent.Area.Elimination -> "elimination"
    GalacticEvent.Area.GameEnd -> "game end"
    GalacticEvent.Area.Leaders -> "leaders"
    GalacticEvent.Area.Limits -> "limits"
    GalacticEvent.Area.Map -> "map"
    GalacticEvent.Area.Movement -> "movement"
    GalacticEvent.Area.Scoring -> "scoring"
    GalacticEvent.Area.Setup -> "setup"
    GalacticEvent.Area.Technology -> "technology"
    GalacticEvent.Area.Units -> "units"
}

private fun GalacticEvent.Effect.lines() = listOfNotNull(
    publicsPerStatusPhase?.let {
        when (it) {
            GalacticEvent.PublicsPerStatusPhase.Unlimited -> "No limit on public objectives scored per status phase"
        }
    },
    publicsRevealed?.let {
        when (it) {
            GalacticEvent.PublicsRevealed.AllAtSetup -> "All public objectives are revealed at setup"
        }
    },
    gameEnds?.let {
        when (it) {
            GalacticEvent.GameEnds.EndOfStatusPhaseWithTargetReached -> {
                "The game ends after the status phase in which the target score is reached"
            }
        }
    },
    winner?.let {
        when (it) {
            GalacticEvent.Winner.MostVp -> "Most victory points wins"
        }
    },
    tieBreak?.let {
        when (it) {
            GalacticEvent.TieBreak.PlanetInfluencePlusUnspentTradeGoods -> {
                "Tie break: planet influence plus unspent trade goods"
            }
        }
    },
    commodityLimit?.let {
        when (it) {
            GalacticEvent.CommodityLimit.Unlimited -> "No limit on commodities held"
        }
    },
    replenishGains?.let {
        when (it) {
            GalacticEvent.ReplenishGains.CommodityValue -> {
                "Replenishing adds your commodity value to what you already hold"
            }
        }
    },
)

private fun GalacticEvent.WithoutPok.label() = when (this) {
    GalacticEvent.WithoutPok.Playable -> "Playable"
    GalacticEvent.WithoutPok.Partial -> "Playable, leaving out the Prophecy of Kings parts"
    GalacticEvent.WithoutPok.Removed -> "Not used"
    GalacticEvent.WithoutPok.Unclear -> "Not settled; agree at the table"
}
