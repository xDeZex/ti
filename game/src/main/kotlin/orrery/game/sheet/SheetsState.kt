package orrery.game.sheet

import orrery.catalog.Faction
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.catalog.Ruleset
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.event.CounterSet
import orrery.game.event.LeaderSet
import orrery.game.event.NoteSet
import orrery.game.event.PlanetExhaustedSet
import orrery.game.event.PlanetGained
import orrery.game.event.PlanetLost
import orrery.game.event.RelicGained
import orrery.game.event.RelicLost
import orrery.game.event.SeatEdited
import orrery.game.event.SetupEvent
import orrery.game.event.SheetEvent
import orrery.game.event.TechGained
import orrery.game.event.TechLost
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/**
 * What the log says about one seat. Only what was tapped is stored: what the faction starts with is added by the
 * queries, so that a seat whose faction is changed starts with the new one's.
 *
 * @property gained technologies taken, and [lost] those given up, the faction's starting ones included
 * @property planets held planets in the order gained; the value says whether it is exhausted
 */
data class Sheet(
    val counters: Map<Counter, Int> = emptyMap(),
    val gained: List<TechId> = emptyList(),
    val lost: Set<TechId> = emptySet(),
    val planets: Map<PlanetId, Boolean> = emptyMap(),
    val planetsLost: Set<PlanetId> = emptySet(),
    val leaders: Map<String, LeaderStatus> = emptyMap(),
    val relics: List<RelicId> = emptyList(),
    val note: String = "",
)

data class SheetsState(val sheets: Map<SeatId, Sheet> = emptyMap())

internal fun reduce(state: GameState, event: SheetEvent, at: Long): SheetsState {
    val sheets = state.sheets
    val seat = event.seat
    if (state.seat(seat) == null) return sheets
    fun SheetsState.change(id: SeatId = seat, how: Sheet.() -> Sheet) =
        SheetsState(this.sheets + (id to (this.sheets[id] ?: Sheet()).how()))
    return when (event) {
        is CounterSet -> sheets.change { copy(counters = counters + (event.counter to maxOf(0, event.value))) }

        is TechGained -> sheets.change {
            copy(gained = if (event.tech in gained) gained else gained + event.tech, lost = lost - event.tech)
        }

        is TechLost -> sheets.change { copy(gained = gained - event.tech, lost = lost + event.tech) }

        is PlanetGained -> {
            val others = sheets.sheets.keys.filter { it != seat }
            others.fold(sheets) { all, other -> all.change(other) { copy(planets = planets - event.planet) } }
                .change {
                    copy(
                        planets = planets + (event.planet to (planets[event.planet] ?: false)),
                        planetsLost = planetsLost - event.planet,
                    )
                }
        }

        is PlanetLost -> sheets.change {
            copy(planets = planets - event.planet, planetsLost = planetsLost + event.planet)
        }

        is PlanetExhaustedSet -> sheets.change { copy(planets = planets + (event.planet to event.exhausted)) }

        is LeaderSet -> sheets.change { copy(leaders = leaders + (event.leader to event.status)) }

        is RelicGained -> {
            val others = sheets.sheets.keys.filter { it != seat }
            others.fold(sheets) { all, other -> all.change(other) { copy(relics = relics - event.relic) } }
                .change { copy(relics = if (event.relic in relics) relics else relics + event.relic) }
        }

        is RelicLost -> sheets.change { copy(relics = relics - event.relic) }

        is NoteSet -> sheets.change { copy(note = event.text) }
    }
}

/**
 * The sheets after a seat was edited. Another faction instead of the old one takes away what hung on the old: its home
 * planets, its own technologies, which of them were given up, and how its leaders stood. What the seat took from the
 * table stays. A first choice of faction changes nothing.
 */
internal fun reseat(state: GameState, event: SetupEvent): SheetsState {
    // A sheet hangs on its seat's faction, so an edit of the seat reaches the sheets too.
    if (event !is SeatEdited) return state.sheets
    val old = state.faction(event.seat)
    val sheet = state.sheets.sheets[event.seat]
    if (old == null || sheet == null || old.id == event.faction) return state.sheets
    val flipped = event.faction?.takeIf { it == old.flipsTo || it == old.flipsFrom }?.let(state.setup.ruleset::faction)
    if (flipped != null) return SheetsState(state.sheets.sheets + (event.seat to state.turnedOver(sheet, old, flipped)))
    val home = old.homePlanets.toSet()
    val owner = event.faction?.let(state.setup.ruleset::faction)?.let { it.ruleFactionId ?: it.id }
    val reset = sheet.copy(
        gained = sheet.gained.filter {
            val factionId = state.setup.ruleset.technology(it)?.factionId
            factionId == null || factionId == owner
        },
        lost = emptySet(),
        planets = sheet.planets - home,
        planetsLost = sheet.planetsLost - home,
        leaders = emptyMap(),
    )
    return SheetsState(state.sheets.sheets + (event.seat to reset))
}

/** The Firmament's sheet on its other side, the Obsidian's, or back: the same cards and planets, turned over. */
private fun GameState.turnedOver(sheet: Sheet, from: Faction, to: Faction): Sheet {
    fun TechId.other() = setup.ruleset.technology(this)?.takeIf { it.factionId == from.id }?.flipSideId ?: this
    val homes = from.homePlanets.zip(to.homePlanets).toMap()
    fun PlanetId.other() = homes[this] ?: this
    return sheet.copy(
        gained = sheet.gained.map { it.other() },
        lost = sheet.lost.map { it.other() }.toSet(),
        planets = sheet.planets.mapKeys { it.key.other() },
        planetsLost = sheet.planetsLost.map { it.other() }.toSet(),
        leaders = emptyMap(),
    )
}

private val SheetEvent.seat: SeatId
    get() = when (this) {
        is CounterSet -> seat
        is TechGained -> seat
        is TechLost -> seat
        is PlanetGained -> seat
        is PlanetLost -> seat
        is PlanetExhaustedSet -> seat
        is LeaderSet -> seat
        is RelicGained -> seat
        is RelicLost -> seat
        is NoteSet -> seat
    }

internal fun advise(state: GameState, ruleset: Ruleset, event: SheetEvent): List<Advice> = when (event) {
    is CounterSet -> state.adviseCounter(event)
    is TechGained -> state.adviseTech(event)
    else -> emptyList()
}

internal fun summarize(state: GameState, event: SheetEvent): String {
    val name = state.nameOf(event.seat)
    return when (event) {
        is CounterSet -> {
            val change = event.value - state.count(event.seat, event.counter)
            "$name ${if (change < 0) "−${-change}" else "+$change"} ${event.counter.label}"
        }

        is TechGained -> "$name gained ${state.techName(event.tech)}"

        is TechLost -> "$name lost ${state.techName(event.tech)}"

        is PlanetGained -> "$name took ${state.planetName(event.planet)}"

        is PlanetLost -> "$name lost ${state.planetName(event.planet)}"

        is PlanetExhaustedSet ->
            "$name ${if (event.exhausted) "exhausted" else "readied"} ${state.planetName(event.planet)}"

        is LeaderSet -> {
            val before = state.leadersOf(event.seat).find { it.leader.id == event.leader }?.status
            val unlocked = before == LeaderStatus.Locked && event.status == LeaderStatus.Ready
            val now = if (unlocked) "unlocked" else event.status.name.lowercase()
            "$name: ${state.leaderName(event.seat, event.leader)} $now"
        }

        is RelicGained -> "$name gained ${state.relicName(event.relic)}"

        is RelicLost -> "$name lost ${state.relicName(event.relic)}"

        is NoteSet -> "$name's note changed"
    }
}
