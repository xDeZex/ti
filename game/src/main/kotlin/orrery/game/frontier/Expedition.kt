package orrery.game.frontier

import orrery.catalog.ExpeditionSlice
import orrery.catalog.ExpeditionSliceId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.SliceClaimed
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.setup.isPlaying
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
 * breakthrough, in the same act, and a seat left with no slice gives back the one its claim brought. [from] is who
 * the screen showed as its claimant, null while free; nothing where that is no longer so.
 */
fun GameState.claimSlice(seat: SeatId, slice: ExpeditionSliceId, from: SeatId? = claimant(slice)): List<GameEvent> {
    val holder = claimant(slice)
    if (holder != from || holder == seat || !isPlaying(seat)) return emptyList()
    return holder?.let { takeBackBreakthrough(it) }.orEmpty() +
        SliceClaimed(seat, slice) +
        if (claimBringsBreakthrough(seat)) setBreakthrough(seat, owned = true) else emptyList()
}

internal fun GameState.sliceName(id: ExpeditionSliceId): String = setup.ruleset.expeditionSlice(id)?.name ?: id.value

/**
 * The claim [seat] would make on [slice] now. Taking a claimed slice corrects who claimed it, not when.
 *
 * A slice is claimed as a turn ends, so the table may tap "End turn" before the claim or after it: the seat whose turn
 * has just ended still claims for that one. A seat that is alone in the round is at once in its next turn, so it has one
 * such late claim, and the one after that is for the turn it is in.
 */
internal fun GameState.claimOf(seat: SeatId, slice: ExpeditionSliceId): Claim {
    frontier.claims[slice]?.let { return it.copy(seat = seat) }
    // The turns of the round before are no longer counted; no turn of this one has the number 0.
    if (round.phase == Phase.Strategy) return Claim(seat, TurnNumber(round.number, 0))
    val ended = TurnNumber(round.number, round.turnsEnded)
    val late = seat == round.lastTurn &&
        (seat != activeSeat() || frontier.claims.values.none { it.seat == seat && it.turn == ended && it.late })
    return Claim(seat, if (late) ended else ended.copy(turn = ended.turn + 1), late)
}

internal fun GameState.adviseClaim(event: SliceClaimed): List<Advice> {
    val holder = claimant(event.slice)
    val turn = claimOf(event.seat, event.slice).turn
    val another = frontier.claims.any { (slice, claim) ->
        slice != event.slice && claim.seat == event.seat && claim.turn == turn
    }
    return listOfNotNull(
        holder?.let {
            Advice("expedition.claimed", "${nameOf(it)} has already claimed the ${sliceName(event.slice)} slice.")
        },
        Advice("expedition.secondClaim", "${nameOf(event.seat)} has already claimed a slice this turn.")
            .takeIf { another },
    )
}
