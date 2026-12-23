package orrery.game.score

import orrery.catalog.Objective
import orrery.catalog.ObjectiveId
import orrery.catalog.Ruleset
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
import orrery.game.log.Act
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.log.plus
import orrery.game.round.Phase
import orrery.game.setup.nameOf
import orrery.game.setup.seat

/** [round], [phase] and [at] say when the point was given. */
data class Grant(
    val id: GrantId,
    val seat: SeatId,
    val source: VpSource,
    val points: Int,
    val round: Int,
    val phase: Phase,
    val at: Long,
)

/**
 * [grants] are the live ones, oldest first. [lastGrant] was the highest id given out, also when revoked since.
 * [revealed] are the public objectives face up, in the order they were turned. [secretCounts] holds the seats whose
 * count was set. [winner] is set
 * while the game is over.
 */
data class ScoreState(
    val grants: List<Grant> = emptyList(),
    val lastGrant: GrantId = GrantId(0),
    val revealed: List<ObjectiveId> = emptyList(),
    val secretCounts: Map<SeatId, Int> = emptyMap(),
    val winner: SeatId? = null,
)

internal fun reduce(state: GameState, event: ScoreEvent, at: Long): ScoreState {
    val score = state.score
    return when (event) {
        is VpGranted -> if (state.seat(event.seat) != null && event.grant.number > score.lastGrant.number) {
            score.copy(
                grants = score.grants +
                    Grant(
                        event.grant,
                        event.seat,
                        event.source,
                        event.points,
                        state.round.number,
                        state.round.phase,
                        at,
                    ),
                lastGrant = event.grant,
            )
        } else {
            score
        }

        is VpRevoked -> score.copy(grants = score.grants.filter { it.id != event.grant })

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
            score.copy(winner = event.seat)
        } else {
            score
        }

        GameReopened -> score.copy(winner = null)
    }
}

internal fun advise(state: GameState, ruleset: Ruleset, event: ScoreEvent): List<Advice> {
    val ended = state.score.winner != null && event !is VpRevoked && event != GameReopened
    val broken = when (event) {
        is VpGranted -> adviseGrant(state, ruleset, event)
        is ObjectiveRevealed -> adviseReveal(state, ruleset, event.objective)
        is SecretCountSet -> listOfNotNull(SECRET_CAP.takeIf { event.count > ruleset.limits().secretCap })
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
private val OVER_TARGET = Advice("over-target", "This seat is already at the target.")
private val GAME_OVER = Advice("game-over", "The game has already ended.")

private const val STAGE_SIZE = 5

private fun adviseReveal(state: GameState, ruleset: Ruleset, id: ObjectiveId): List<Advice> {
    val stage = ruleset.objective(id)?.stage
    if (stage == null || id in state.score.revealed) return emptyList()
    val up = state.score.revealed.mapNotNull { ruleset.objective(it)?.stage }
    return listOfNotNull(
        STAGE_ORDER.takeIf { !ruleset.publicsOpenFromSetup && stage == 2 && up.count { it == 1 } < STAGE_SIZE },
        TOO_MANY_STAGE.takeIf { up.count { it == stage } >= STAGE_SIZE },
    )
}

private fun adviseGrant(state: GameState, ruleset: Ruleset, event: VpGranted): List<Advice> = listOfNotNull(
    OVER_TARGET.takeIf { event.points > 0 && state.granted(event.seat) >= ruleset.config.vpTarget },
    CUSTODIANS_TWICE.takeIf { event.source == VpSource.Custodians && event.points > 0 && state.custodiansTaken() },
) + adviseObjective(state, ruleset, event)

private fun adviseObjective(state: GameState, ruleset: Ruleset, event: VpGranted): List<Advice> {
    val source = event.source as? VpSource.Objective ?: return emptyList()
    val card = ruleset.objective(source.id) ?: return emptyList()
    val secret = card.type == Objective.Type.Secret
    val limits = ruleset.limits()
    val limit = if (secret) limits.secretsPerStatus else limits.publicsPerStatus
    val scoredNow = state.ledger(event.seat).count {
        it.round == state.round.number && it.phase == Phase.Status && state.isOfType(it.source, card.type)
    }
    val atLimit = state.round.phase == Phase.Status && limit != null && scoredNow >= limit
    val others = state.score.grants.any { it.seat != event.seat && it.source == source }
    val held = (state.scoredSecrets(event.seat) + card).distinct().size
    return listOfNotNull(
        (if (secret) SECRET_LIMIT else PUBLIC_LIMIT).takeIf { atLimit },
        SECRET_CAP.takeIf { secret && held > limits.secretCap },
        SECRET_TAKEN.takeIf { secret && others },
    )
}

private fun GameState.isOfType(source: VpSource, type: Objective.Type) =
    source is VpSource.Objective && setup.ruleset.objective(source.id)?.type == type

internal fun summarize(state: GameState, event: ScoreEvent): String = when (event) {
    is VpGranted -> when (val source = event.source) {
        is VpSource.Objective -> "${state.nameOf(event.seat)} scored ${state.objectiveName(source.id)}"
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
    return "${nameOf(seat)} ${signed((this + Act(0, listOf(event))).points(seat) - points(seat))} $what"
}

private fun signed(points: Int) = if (points < 0) "−${-points}" else "+$points"
