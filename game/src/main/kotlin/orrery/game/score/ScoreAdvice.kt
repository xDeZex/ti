package orrery.game.score

import orrery.catalog.ObjectiveId
import orrery.catalog.secretCap
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.GameReopened
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.ScoreEvent
import orrery.game.event.SecretCountSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.Advice
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.setup.nameOf
import orrery.game.sheet.relicsOf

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
