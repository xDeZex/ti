package orrery.game.frontier

import orrery.catalog.ExpeditionSliceId
import orrery.game.SeatId
import orrery.game.event.BreakthroughSet
import orrery.game.event.FractureOpenSet
import orrery.game.event.FractureRolled
import orrery.game.event.FrontierEvent
import orrery.game.event.SliceClaimed
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/**
 * Only what was tapped is stored; what a faction or an event starts with is added by the queries.
 *
 * @property claims the claimed slices of the expedition, in the order they were first claimed
 * @property breakthroughs the seats whose breakthrough was gained or lost; the query is `hasBreakthrough()`
 * @property fractureOpen null until a roll or a correction says so; the query is `isFractureOpen()`
 * @property broughtByClaim the seats whose first claim brought their breakthrough, while they hold a slice and the card
 * @property openedByCard the seat whose breakthrough put the Fracture into play itself, while it is open by that
 * @property rollsOwed the seats that gained a breakthrough and have not rolled for the Fracture yet, oldest first; the
 *   seats that started with theirs are added by the query
 * @property rolled the seats that have rolled for the Fracture
 */
data class FrontierState(
    val claims: Map<ExpeditionSliceId, Claim> = emptyMap(),
    val breakthroughs: Map<SeatId, Boolean> = emptyMap(),
    val fractureOpen: Boolean? = null,
    val rollsOwed: List<SeatId> = emptyList(),
    val lastRoll: FractureRoll? = null,
    val broughtByClaim: Set<SeatId> = emptySet(),
    val openedByCard: SeatId? = null,
    val rolled: Set<SeatId> = emptySet(),
)

/** [turn] is the turn the slice was claimed at the end of; [late] when "End turn" was tapped before the claim. */
data class Claim(val seat: SeatId, val turn: TurnNumber, val late: Boolean = false)

/** The [turn]th turn of a [round], counted from 1. */
data class TurnNumber(val round: Int, val turn: Int)

data class FractureRoll(val seat: SeatId, val value: Int)

internal fun reduce(state: GameState, event: FrontierEvent, at: Long): FrontierState {
    val frontier = state.frontier
    return when (event) {
        is SliceClaimed -> if (state.seat(event.seat) != null &&
            state.setup.ruleset.expeditionSlice(event.slice) != null
        ) {
            state.withClaim(event)
        } else {
            frontier
        }

        is BreakthroughSet -> if (state.seat(event.seat) != null) state.withBreakthrough(event) else frontier

        is FractureRolled -> if (state.seat(event.seat) != null && event.value in state.setup.ruleset.fractureDie) {
            val opens = event.value in state.setup.ruleset.fractureOpensOn
            frontier.copy(
                fractureOpen = if (opens) true else frontier.fractureOpen,
                rollsOwed = if (opens) emptyList() else frontier.rollsOwed - event.seat,
                lastRoll = FractureRoll(event.seat, event.value),
                rolled = frontier.rolled + event.seat,
                openedByCard = frontier.openedByCard.takeUnless { opens },
            )
        } else {
            frontier
        }

        is FractureOpenSet -> frontier.copy(
            fractureOpen = event.open,
            rollsOwed = emptyList(),
            openedByCard = frontier.openedByCard.takeIf { event.open },
        )
    }
}

private fun GameState.withClaim(event: SliceClaimed): FrontierState {
    val brings = claimBringsBreakthrough(event.seat)
    val claims = frontier.claims + (event.slice to claimOf(event.seat, event.slice))
    val holders = claims.values.map { it.seat }.toSet()
    val brought = if (brings) frontier.broughtByClaim + event.seat else frontier.broughtByClaim
    return frontier.copy(claims = claims, broughtByClaim = brought intersect holders)
}

private fun GameState.withBreakthrough(event: BreakthroughSet): FrontierState {
    val gained = event.owned && !hasBreakthrough(event.seat)
    return frontier.copy(
        breakthroughs = frontier.breakthroughs + (event.seat to event.owned),
        rollsOwed = when {
            !event.owned -> frontier.rollsOwed - event.seat
            gained && !isFractureOpen() -> frontier.rollsOwed + event.seat
            else -> frontier.rollsOwed
        },
        broughtByClaim = if (event.owned) frontier.broughtByClaim else frontier.broughtByClaim - event.seat,
        // The card comes first and the Fracture opens by it in the same act.
        openedByCard = when {
            !event.owned -> frontier.openedByCard.takeIf { it != event.seat }
            gained && opensFracture(event.seat) -> event.seat
            else -> frontier.openedByCard
        },
    )
}

private val NOT_IN_GAME = Advice("frontier.notInGame", "This game is played without Thunder's Edge.")

internal fun advise(state: GameState, event: FrontierEvent): List<Advice> =
    listOfNotNull(NOT_IN_GAME.takeIf { !state.setup.ruleset.hasExpedition }) +
        if (event is SliceClaimed) state.adviseClaim(event) else emptyList()

internal fun summarize(state: GameState, event: FrontierEvent): String = when (event) {
    is SliceClaimed -> "${state.nameOf(event.seat)} claimed the ${state.sliceName(event.slice)} slice"

    is BreakthroughSet -> {
        val card = state.breakthrough(event.seat)?.name ?: "a breakthrough"
        "${state.nameOf(event.seat)} ${if (event.owned) "gained" else "lost"} $card"
    }

    is FractureRolled -> {
        val opens = event.value in state.setup.ruleset.fractureOpensOn
        "${state.nameOf(event.seat)} rolled ${event.value}, the Fracture ${if (opens) "opens" else "stays closed"}"
    }

    is FractureOpenSet -> "The Fracture is ${if (event.open) "open" else "closed"}"
}
