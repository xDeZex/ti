package orrery.game.frontier

import orrery.catalog.ExpeditionSlice
import orrery.catalog.ExpeditionSliceId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.SliceClaimed
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** A slice of the expedition with its [claimant], null while it is free. */
data class SliceOnBoard(val slice: ExpeditionSlice, val claimant: Seat?)

/** The expedition board; empty in a game without it. */
fun GameState.expedition(): List<SliceOnBoard> =
    setup.ruleset.expeditionSlices().map { SliceOnBoard(it, claimant(it.id)?.let(::seat)) }

/** Who has claimed the slice; null while it is free. */
fun GameState.claimant(slice: ExpeditionSliceId): SeatId? = frontier.claims[slice]?.seat

/**
 * Takes the slice from whoever had it; nothing when it is the seat's already. The first slice a seat claims brings its
 * breakthrough, in the same act, and a seat left with no slice gives back the one its claim brought.
 */
fun GameState.claimSlice(seat: SeatId, slice: ExpeditionSliceId): List<GameEvent> {
    val holder = claimant(slice)
    if (holder == seat) return emptyList()
    val first = frontier.claims.values.none { it.seat == seat }
    return holder?.let { takeBackBreakthrough(it) }.orEmpty() +
        SliceClaimed(seat, slice) +
        if (first) setBreakthrough(seat, owned = true) else emptyList()
}

internal fun GameState.sliceName(id: ExpeditionSliceId): String = setup.ruleset.expeditionSlice(id)?.name ?: id.value

/**
 * The turn a claim by [seat] belongs to. A slice is claimed as a turn ends, so the table may tap "End turn" before the
 * claim or after it: the seat whose turn has just ended still claims for that one.
 */
internal fun GameState.claimTurn(seat: SeatId): TurnNumber {
    val justEnded = seat == round.lastTurn && seat != activeSeat()
    return TurnNumber(round.number, if (justEnded) round.turnsEnded else round.turnsEnded + 1)
}

internal fun GameState.adviseClaim(event: SliceClaimed): List<Advice> {
    val holder = claimant(event.slice)
    val claim = Claim(event.seat, claimTurn(event.seat))
    return listOfNotNull(
        holder?.let {
            Advice("expedition.claimed", "${nameOf(it)} has already claimed the ${sliceName(event.slice)} slice.")
        },
        Advice("expedition.secondClaim", "${nameOf(event.seat)} has already claimed a slice this turn.")
            .takeIf { claim in frontier.claims.values },
    )
}
