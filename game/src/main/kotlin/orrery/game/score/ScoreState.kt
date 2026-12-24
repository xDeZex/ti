package orrery.game.score

import orrery.catalog.ObjectiveId
import orrery.catalog.imperialRiderSource
import orrery.catalog.secretCap
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameEnded
import orrery.game.event.GameReopened
import orrery.game.event.ObjectiveRemoved
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.ScoreEvent
import orrery.game.event.SecretCountSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.round.Phase
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.sheet.relicsOf

/**
 * [points] are as given, and [moved] is how far they took the score the table sees. [round], [phase] and [at] say when
 * the point was given. [capped] is that of the `VpGranted`.
 */
data class Grant(
    val id: GrantId,
    val seat: SeatId,
    val source: VpSource,
    val points: Int,
    val round: Int,
    val phase: Phase,
    val at: Long,
    val moved: Int,
    val capped: Boolean,
)

/**
 * A step of a seat's score: the [sum] it came to in [round] and [phase], at the time [at]. The sum can lie past 0 and
 * the target, as a grant that is not capped takes it there and the target can be edited. [grant] is the one that made
 * the step or, where a card was lost, the last one before it. With [rider] it was a rider's point on an agenda, which comes
 * after what the card itself moves in the same act.
 */
data class Mark(val sum: Int, val grant: GrantId, val round: Int, val phase: Phase, val at: Long, val rider: Boolean)

/**
 * [grants] are the live ones, oldest first. [lastGrant] was the highest id given out, also when revoked since.
 * [revealed] are the public objectives face up, in the order they were turned. [secretCounts] holds the seats whose
 * count was set. [winner] is set while the game is over; [behind] where the table stopped before the rules ended it, and
 * is how many points the best of the others then had more than the winner. [tracks] holds the way each seat's score has
 * come, oldest first.
 */
data class ScoreState(
    val grants: List<Grant> = emptyList(),
    val lastGrant: GrantId = GrantId(0),
    val revealed: List<ObjectiveId> = emptyList(),
    val secretCounts: Map<SeatId, Int> = emptyMap(),
    val winner: SeatId? = null,
    val behind: Int? = null,
    val tracks: Map<SeatId, List<Mark>> = emptyMap(),
) {
    internal fun track(seat: SeatId): List<Mark> = tracks[seat].orEmpty()

    internal fun sum(seat: SeatId): Int = track(seat).lastOrNull()?.sum ?: 0
}

internal fun reduce(state: GameState, event: ScoreEvent, at: Long): ScoreState {
    val score = state.score
    return when (event) {
        is VpGranted -> if (state.seat(event.seat) != null && event.grant.number > score.lastGrant.number) {
            state.granted(event, at)
        } else {
            score
        }

        is VpRevoked -> score.grants.find { it.id == event.grant }
            ?.let { grant -> state.withdrawn(grant, at).let { if (event.emptied) it.emptied(grant.seat) else it } }
            ?: score

        is ObjectiveRevealed -> if (event.objective in score.revealed) {
            score
        } else {
            score.copy(revealed = score.revealed + event.objective)
        }

        is ObjectiveRemoved -> score.copy(revealed = score.revealed - event.objective)

        is SecretCountSet -> if (state.seat(event.seat) != null && event.count >= 0) {
            score.copy(secretCounts = score.secretCounts + (event.seat to event.count))
        } else {
            score
        }

        is GameEnded -> if (score.winner == null && state.seat(event.seat) != null) {
            val early = event.seat !in state.winnerChoices().seats
            score.copy(winner = event.seat, behind = if (early) state.behind(event.seat) else null)
        } else {
            score
        }

        GameReopened -> score.copy(winner = null, behind = null)
    }
}

private fun GameState.granted(event: VpGranted, at: Long): ScoreState {
    val before = points(event.seat)
    val sum = if (event.capped) shown(before + event.points) else score.sum(event.seat) + event.points
    val moved = shown(sum) - before
    val grant = Grant(
        event.grant,
        event.seat,
        event.source,
        event.points,
        round.number,
        round.phase,
        at,
        moved,
        event.capped,
    )
    val given = score.copy(grants = score.grants + grant, lastGrant = event.grant)
    // One that changes nothing leaves the track alone, also where a lowered target hides a part of the sum.
    return if (event.capped && moved == 0) given else given.marked(this, event.seat, sum, at, isRider(event.source))
}

private fun GameState.isRider(source: VpSource): Boolean =
    round.phase == Phase.Agenda && source == VpSource.Named(setup.ruleset.imperialRiderSource())

/**
 * The score without [grant]. A card that leaves the player costs its points there and then. Anything else is a mistake
 * taken back: the track becomes what it would have been, so that it does not change when the target was reached.
 */
private fun GameState.withdrawn(grant: Grant, at: Long): ScoreState {
    val left = score.copy(grants = score.grants - grant)
    val track = score.track(grant.seat)
    val before = points(grant.seat)
    return when {
        !grant.capped -> left.withTrack(grant.seat, track.from(grant.id) { it - grant.points })

        isMovable(grant) && grant.points > 0 -> {
            val sum = shown(before - grant.points)
            if (sum == before) left else left.marked(this, grant.seat, sum, at)
        }

        grant.moved == 0 -> left

        else -> left.withTrack(grant.seat, track.from(grant.id) { shown(shown(it) - grant.moved) })
    }
}

/** [seat]'s score back at 0, if no grant is left to account for it. */
private fun ScoreState.emptied(seat: SeatId): ScoreState {
    if (sum(seat) == 0 || grants.any { it.seat == seat }) return this
    val track = track(seat)
    return withTrack(seat, track.dropLast(1) + track.last().copy(sum = 0))
}

private fun ScoreState.marked(state: GameState, seat: SeatId, sum: Int, at: Long, rider: Boolean = false): ScoreState =
    withTrack(seat, track(seat) + Mark(sum, lastGrant, state.round.number, state.round.phase, at, rider))

private fun ScoreState.withTrack(seat: SeatId, track: List<Mark>) = copy(tracks = tracks + (seat to track))

/** The marks with the sums from that of [grant] on changed. */
private fun List<Mark>.from(grant: GrantId, change: (Int) -> Int): List<Mark> =
    map { if (it.grant.number >= grant.number) it.copy(sum = change(it.sum)) else it }

internal fun advise(state: GameState, event: ScoreEvent): List<Advice> {
    val ended = state.score.winner != null && event !is VpRevoked && event != GameReopened
    val broken = when (event) {
        is VpGranted -> adviseGrant(state, event)
        is ObjectiveRevealed -> adviseReveal(state, event.objective)
        is SecretCountSet -> listOfNotNull(SECRET_CAP.takeIf { event.count > state.capFor(event.seat) })
        is VpRevoked -> listOfNotNull(oldScore(state, event.grant))
        else -> emptyList()
    }
    return listOfNotNull(GAME_OVER.takeIf { ended }) + broken
}

private val STAGE_ORDER = Advice("stage-order", "Stage II normally waits until all five stage I are up.")
private val TOO_MANY_STAGE = Advice("too-many-stage", "The deck only holds five cards of each stage.")
private val PUBLIC_LIMIT = Advice("public-limit", "This seat has scored its public objective for this status phase.")
private val SECRET_LIMIT = Advice("secret-limit", "This seat has scored its secret for this status phase.")
private val SECRET_CAP = Advice("secret-cap", "That is more secrets than one seat may hold.")
private val SECRET_TAKEN = Advice("secret-taken", "Another seat has already scored this secret.")
private val CUSTODIANS_TWICE = Advice("custodians-twice", "The custodians point has already been taken.")
private val POINT_HELD = Advice("point-held", "There is only one of this point, and it is already held.")
private val OVER_TARGET = Advice("over-target", "This seat is already at the target.")
private val GAME_OVER = Advice("game-over", "The game has already ended.")

private const val STAGE_SIZE = 5

private fun adviseReveal(state: GameState, id: ObjectiveId): List<Advice> {
    val ruleset = state.setup.ruleset
    val stage = ruleset.objective(id)?.stage
    if (stage == null || id in state.score.revealed) return emptyList()
    val up = state.score.revealed.mapNotNull { ruleset.objective(it)?.stage }
    val extras = state.extraPublicStages()
    fun upOf(stage: Int) = up.count { it == stage }
    fun sizeOf(stage: Int) = STAGE_SIZE + extras.count { it == stage }
    // An extra stage II card is on top of the deck's order, so it may come before the stage I are all up.
    val early = stage == 2 && upOf(2) >= extras.count { it == 2 } && upOf(1) < sizeOf(1)
    return listOfNotNull(
        STAGE_ORDER.takeIf { !ruleset.publicsOpenFromSetup && early },
        TOO_MANY_STAGE.takeIf { upOf(stage) >= sizeOf(stage) },
    )
}

private fun adviseGrant(state: GameState, event: VpGranted): List<Advice> = listOfNotNull(
    OVER_TARGET.takeIf { event.points > 0 && state.points(event.seat) >= state.setup.ruleset.config.vpTarget },
    CUSTODIANS_TWICE.takeIf { event.source == VpSource.Custodians && event.points > 0 && state.custodiansTaken() },
    POINT_HELD.takeIf { event.points > 0 && state.holdsSinglePoint(event.source) },
) + adviseObjective(state, event)

/** A scored objective stays scored, so one from an earlier round is more likely tapped by mistake than put right. */
private fun oldScore(state: GameState, id: GrantId): Advice? {
    val grant = state.score.grants.find { it.id == id }?.takeIf { it.round < state.round.number } ?: return null
    val source = grant.source as? VpSource.Objective ?: return null
    val scored = "${state.nameOf(grant.seat)} scored ${state.objectiveName(source.id)} in round ${grant.round}"
    return Advice("old-score", "$scored. A scored objective normally stays scored.")
}

private fun GameState.holdsSinglePoint(source: VpSource) =
    source is VpSource.Named && setup.ruleset.isSinglePoint(source.id) &&
        score.grants.any { it.source == source && it.points > 0 }

private fun adviseObjective(state: GameState, event: VpGranted): List<Advice> {
    val ruleset = state.setup.ruleset
    val source = event.source as? VpSource.Objective ?: return emptyList()
    val card = ruleset.objective(source.id) ?: return emptyList()
    // Scored for a plot card, it is outside every limit.
    if (event.points == 0) return emptyList()
    val secret = state.isSecret(card)
    val limits = ruleset.limits()
    val limit = if (secret) limits.secretsPerStatus else limits.publicsPerStatus
    val scoredNow = state.ledger(event.seat).count {
        it.round == state.round.number && it.phase == Phase.Status && !it.isPlot() &&
            state.countsAsSecret(it.source) == secret
    }
    val atLimit = state.round.phase == Phase.Status && limit != null && scoredNow >= limit
    val held = (state.ownSecrets(event.seat) + card).distinct().size
    return listOfNotNull(
        (if (secret) SECRET_LIMIT else PUBLIC_LIMIT).takeIf { atLimit },
        SECRET_CAP.takeIf { secret && held > state.capFor(event.seat) },
        SECRET_TAKEN.takeIf { card in state.takenSecrets(event.seat) },
    )
}

private fun GameState.capFor(seat: SeatId) = setup.ruleset.secretCap(relicsOf(seat))

/** Null for points that are not from an objective. */
private fun GameState.countsAsSecret(source: VpSource): Boolean? =
    (source as? VpSource.Objective)?.let { setup.ruleset.objective(it.id) }?.let { isSecret(it) }

internal fun summarize(state: GameState, event: ScoreEvent): String = when (event) {
    is VpGranted -> when (val source = event.source) {
        is VpSource.Objective -> {
            val plot = if (event.points == 0) " for a plot card" else ""
            "${state.nameOf(event.seat)} scored ${state.objectiveName(source.id)}$plot"
        }

        else -> state.moved(event.seat, event, source)
    }

    is VpRevoked -> state.score.grants.find { it.id == event.grant }?.let { state.revoked(it, event) }.orEmpty()

    is ObjectiveRevealed -> "Revealed ${state.objectiveName(event.objective)}"

    is ObjectiveRemoved -> "Removed ${state.objectiveName(event.objective)}"

    is SecretCountSet ->
        "${state.nameOf(event.seat)} has ${event.count} ${if (event.count == 1) "secret" else "secrets"}"

    is GameEnded -> "${state.nameOf(event.seat)} won"

    GameReopened -> "Game reopened"
}

private fun GameState.revoked(grant: Grant, event: ScoreEvent): String = when (val source = grant.source) {
    is VpSource.Objective -> "${nameOf(grant.seat)} unscored ${objectiveName(source.id)}"
    else -> moved(grant.seat, event, source)
}

/**
 * What the table sees [event] do to the seat's score, which clamping can make less than the points recorded. A point
 * given by hand is just "VP", the others are named after their source.
 */
private fun GameState.moved(seat: SeatId, event: ScoreEvent, source: VpSource): String {
    val what = if (source is VpSource.Manual) "VP" else sourceName(source)
    return "${nameOf(seat)} ${signed(after(listOf(event)).points(seat) - points(seat))} $what"
}

private fun signed(points: Int) = if (points < 0) "−${-points}" else "+$points"
