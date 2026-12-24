package orrery.game.setup

import orrery.catalog.Faction
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.supportSource
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.EliminatedSet
import orrery.game.event.GameCreated
import orrery.game.event.RulesetEdited
import orrery.game.event.SeatEdited
import orrery.game.event.SetupEvent
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.score.VpSource

/** What speaks against a game of [seats] under [ruleset]; for before there is a game. Empty means fine. */
fun tableAdvice(seats: List<Seat>, ruleset: Ruleset): List<Advice> = issues(seats, ruleset).map { it.advice }

/** An edit is only spoken against for what it brings about, not for what was accepted before it. */
internal fun advise(state: GameState, event: SetupEvent): List<Advice> {
    val seats = state.setup.seats
    val ruleset = state.setup.ruleset
    return when (event) {
        is GameCreated -> if (seats.isEmpty()) {
            val table = event.seats.mapIndexed { index, seat -> seat.copy(id = SeatId(index)) }
            tableAdvice(table, ruleset.playing(event.ruleset))
        } else {
            emptyList()
        }

        is SeatEdited -> {
            val edited = seats.map {
                if (it.id == event.seat) Seat(it.id, event.name, event.color, event.faction) else it
            }
            val advice = brought(issues(seats, ruleset), issues(edited, ruleset))
            // The other side of a faction is never chosen at setup, and is how it is played from the turn-over on.
            if (ruleset.turnsOver(state.seat(event.seat)?.faction, event.faction)) {
                advice.filterNot { it.code == "faction_unavailable" }
            } else {
                advice
            }
        }

        is RulesetEdited -> if (seats.isEmpty()) {
            emptyList()
        } else {
            brought(issues(seats, ruleset), issues(seats, ruleset.playing(event.ruleset)))
        }

        is EliminatedSet -> listOfNotNull(event.takeIf { it.eliminated }?.let { state.supportToReturn(it.seat) })
    }
}

/** Who gave a note is not recorded, so the table is told who holds one. */
private fun GameState.supportToReturn(leaving: SeatId): Advice? {
    val source = VpSource.Named(setup.ruleset.supportSource())
    val holders = seatsPlaying().filter { seat ->
        seat.id != leaving && score.grants.filter { it.seat == seat.id && it.source == source }.sumOf { it.points } > 0
    }
    if (holders.isEmpty()) return null
    val who = if (holders.size == 1) "${holders.single().name} holds" else "${names(holders)} hold"
    val gone = "One from ${nameOf(leaving)} leaves the game with its point: take it off on Score."
    return Advice("support_leaves", "$who Support for the Throne. $gone")
}

private fun Ruleset.turnsOver(from: FactionId?, to: FactionId?): Boolean {
    val old = from?.let(::faction) ?: return false
    return to != null && (to == old.flipsTo || to == old.flipsFrom)
}

/** [about] tells two issues apart whatever the players are called. */
private data class Issue(val about: List<Any>, val advice: Advice)

private fun issue(code: String, about: List<Any>, text: String) = Issue(listOf(code) + about, Advice(code, text))

private fun brought(before: List<Issue>, after: List<Issue>): List<Advice> {
    val known = before.map { it.about }.toSet()
    return after.filter { it.about !in known }.map { it.advice }
}

private fun issues(seats: List<Seat>, ruleset: Ruleset): List<Issue> {
    val held = seats.mapNotNull { seat -> seat.faction?.let(ruleset::faction)?.let { seat to it } }
    return tooManySeats(seats, ruleset) +
        sharedColors(seats) +
        sharedFactions(held) +
        secondVariants(held) +
        borrowedHomes(held, ruleset) +
        outsideBoxes(held, ruleset)
}

private fun tooManySeats(seats: List<Seat>, ruleset: Ruleset): List<Issue> = if (seats.size > ruleset.maxSeats()) {
    listOf(issue("seats_need_pok", emptyList(), "${seats.size} players need Prophecy of Kings."))
} else {
    emptyList()
}

private fun sharedColors(seats: List<Seat>) = seats.groupBy {
    it.color
}.filterValues { it.size > 1 }.map { (color, on) ->
    val name = color.name.lowercase()
    issue("color_taken", listOf(color) + on.map { it.id }, "${names(on)} both use $name.")
}

private fun sharedFactions(held: List<Pair<Seat, Faction>>) =
    held.groupBy({ it.second }, { it.first }).filterValues { it.size > 1 }.map { (faction, on) ->
        issue("faction_taken", listOf(faction.id) + on.map { it.id }, "${names(on)} both play ${faction.name}.")
    }

/** Two different setup variants of one faction; the same variant twice is a taken faction. */
private fun secondVariants(held: List<Pair<Seat, Faction>>) = held
    .filter { it.second.variantOf != null }
    .groupBy { it.second.variantOf }
    .values
    .filter { group -> group.distinctBy { it.second.id }.size > 1 }
    .map { group ->
        val on = group.map { it.first }
        val about = group.map { it.second.id } + on.map { it.id }
        issue("faction_variant_twice", about, "${names(on)} both play the ${group.first().second.shortName}.")
    }

private fun borrowedHomes(held: List<Pair<Seat, Faction>>, ruleset: Ruleset) = held.flatMap { (seat, faction) ->
    val home = faction.excludesFaction?.let(ruleset::faction) ?: return@flatMap emptyList()
    held.filter { it.second.id == home.id }.map { (other, _) ->
        issue(
            "faction_excluded",
            listOf(faction.id, seat.id, other.id),
            "${faction.name} uses the home of ${home.name}, so ${seat.name} and ${other.name} cannot both play.",
        )
    }
}

private fun outsideBoxes(held: List<Pair<Seat, Faction>>, ruleset: Ruleset): List<Issue> {
    val choosable = ruleset.factions().map { it.id }.toSet()
    return held.filter { it.second.id !in choosable }.map { (seat, faction) ->
        val why = if (faction.selectable) "is not in this game's boxes" else "cannot be chosen at setup"
        issue("faction_unavailable", listOf(faction.id, seat.id), "${faction.name} $why.")
    }
}

private fun names(seats: List<Seat>): String = seats.dropLast(1).joinToString { it.name } + " and " + seats.last().name
