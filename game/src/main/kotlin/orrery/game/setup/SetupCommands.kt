package orrery.game.setup

import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.event.GameCreated
import orrery.game.event.GameEvent
import orrery.game.event.RulesetEdited
import orrery.game.event.SeatEdited
import orrery.game.event.TimerSet
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.log.keepingTurn
import orrery.game.round.cardRenames
import orrery.game.sheet.faction
import orrery.game.sheet.readyHomePlanets

val SEAT_COUNTS = 3..8

/** [count] seats with a name and a colour of their own, to be edited. */
fun defaultSeats(count: Int): List<Seat> = PlayerColor.entries.take(count).mapIndexed { index, color ->
    Seat(SeatId(index), "Player ${index + 1}", color)
}

/** Whether the seat's name is one [defaultSeats] gives, which names nobody. Seats move, so any of them counts. */
val Seat.isUnnamed: Boolean get() = defaultSeats(SEAT_COUNTS.last).any { it.name == name.trim() }

/** Gives [seat] the colour [color]; a seat that had it takes the old one in exchange. */
fun List<Seat>.recolored(seat: SeatId, color: PlayerColor): List<Seat> {
    val old = find { it.id == seat }?.color ?: return this
    return map {
        when {
            it.id == seat -> it.copy(color = color)
            it.color == color -> it.copy(color = old)
            else -> it
        }
    }
}

/**
 * These seats without the factions that cannot be played together under [ruleset]: one its boxes leave out, or one
 * another seat rules out. Earlier seats keep theirs, [first] before all.
 */
fun List<Seat>.playable(ruleset: Ruleset, first: SeatId? = null): List<Seat> {
    val taken = mutableSetOf<FactionId>()
    val lost = sortedBy { it.id != first }
        .filterNot { seat ->
            val faction = seat.faction ?: return@filterNot true
            ruleset.factions(taken).any { it.id == faction }.also { if (it) taken += faction }
        }.map { it.id }
        .toSet()
    return map { if (it.id in lost) it.copy(faction = null) else it }
}

/** Gives [seat] the faction [faction], or none, before there is a game; the latest choice wins over the others. */
fun List<Seat>.withFaction(seat: SeatId, faction: FactionId?, ruleset: Ruleset): List<Seat> =
    map { if (it.id == seat) it.copy(faction = faction) else it }.playable(ruleset, first = seat)

/** No game is played to more points; the screens draw every one of them. */
private const val MOST_POINTS = 100

private fun RulesetConfig.bounded() = copy(vpTarget = vpTarget.coerceIn(1, MOST_POINTS))

/**
 * Whether the ruleset this brings, if any, is one that [createGame] and [editRuleset] make. To be asked of what another
 * device sends; a saved game is read as it is.
 */
fun GameEvent.keepsBounds(): Boolean = when (this) {
    is GameCreated -> ruleset == ruleset.bounded()
    is RulesetEdited -> ruleset == ruleset.bounded()
    else -> true
}

/** The first act of a game, which then waits for the first strategy card to be picked; with [timer], on the clock. */
fun createGame(
    seats: List<Seat>,
    ruleset: RulesetConfig,
    speaker: SeatId = SeatId(0),
    timer: TimerRules? = null,
): List<GameEvent> = listOfNotNull(
    GameCreated(seats.map { it.copy(name = it.name.cut()) }, ruleset.bounded(), speaker),
    timer?.let(::TimerSet),
)

/** Nothing for a blank name, or when the seat is no longer called [from]. */
fun GameState.renameSeat(seat: SeatId, name: String, from: String? = seat(seat)?.name): List<GameEvent> =
    editSeat(seat) { if (name.isBlank() || it.name != from) it else it.copy(name = name.trim().cut()) }

/** A colour another seat has is allowed; `advise` speaks against it. */
fun GameState.recolorSeat(seat: SeatId, color: PlayerColor): List<GameEvent> = editSeat(seat) { it.copy(color = color) }

/**
 * Null takes the faction away. One that turns over to its other side readies its home planets, as events of their own:
 * a `SeatEdited` in a saved game keeps meaning what it did.
 */
fun GameState.setFaction(seat: SeatId, faction: FactionId?): List<GameEvent> {
    val edited = editSeat(seat) { it.copy(faction = faction) }
    val turnsOver = faction != null && faction(seat)?.flipsTo == faction
    return if (turnsOver) edited + after(edited).readyHomePlanets(seat) else edited
}

/**
 * Nothing before there is a game, or when nothing changes. Strategy cards in use move over to the new boxes' versions
 * of them.
 */
fun GameState.editRuleset(config: RulesetConfig): List<GameEvent> {
    val wanted = config.bounded()
    if (setup.seats.isEmpty() || wanted == setup.ruleset.config) return emptyList()
    return keepingTurn(listOf(RulesetEdited(wanted)) + cardRenames(setup.ruleset.playing(wanted)))
}

private fun GameState.editSeat(id: SeatId, change: (Seat) -> Seat): List<GameEvent> {
    val before = seat(id) ?: return emptyList()
    val after = change(before)
    if (after == before) return emptyList()
    return keepingTurn(listOf(SeatEdited(id, after.name, after.color, after.faction)))
}
