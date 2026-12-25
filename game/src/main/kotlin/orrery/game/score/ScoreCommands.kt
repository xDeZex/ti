package orrery.game.score

import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.catalog.VpValue
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.agenda.lawMovingWith
import orrery.game.event.GameEnded
import orrery.game.event.GameEvent
import orrery.game.event.GameReopened
import orrery.game.event.ObjectiveRemoved
import orrery.game.event.ObjectiveRevealed
import orrery.game.event.SecretCountSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.round.turnId
import orrery.game.setup.isPlaying
import orrery.game.setup.seat
import orrery.game.sheet.cardMovingWith

// An eliminated seat gets no points, but it can lose those it has.

/** Points [seat] is to get, or to lose when negative. */
data class PointChange(val seat: SeatId, val points: Int, val source: VpSource)

/**
 * The grants of one act. Each is made with those before it counted, so their ids differ; a seat that is not at the
 * table is left out, and so is a point for an eliminated one. With [clamp] a change moves the visible score only as far
 * as 0 and the target allow, and one that cannot move it is left out.
 */
fun GameState.grants(changes: List<PointChange>, clamp: Boolean = false): List<GameEvent> {
    var state = this
    return changes.mapNotNull { change ->
        state.grantFor(change, clamp)?.also { state = state.after(listOf(it)) }
    }
}

/** Moves the seat's score by [change], as far as 0 and the target allow; nothing when it cannot move. */
fun GameState.adjustPoints(seat: SeatId, change: Int): List<GameEvent> =
    grants(listOf(PointChange(seat, change, VpSource.Manual())), clamp = true)

/**
 * Turns a public objective face up; nothing when it already is or is not in this game. [faceUp] says which reveal this
 * is, by the number of cards the screen showed face up, so that two who reveal at once turn up one card.
 *
 * The deck's last card turned up in a status phase, with none missing before it, is that round's reveal wherever it was
 * entered: the step is done with it, or the game would be offered to end a round early.
 */
fun GameState.reveal(objective: ObjectiveId, faceUp: Int = score.revealed.size): List<GameEvent> {
    if (faceUp != score.revealed.size || unrevealed().none { it.id == objective }) return emptyList()
    val turned = listOf(ObjectiveRevealed(objective))
    val last = round.phase == Phase.Status && publicsToTurnUp() == 0 && after(turned).deckSpent()
    return if (last) turned + finishStep(StatusStep.RevealObjective) else turned
}

/** Whether the point of the strategy card Imperial is counted for [seat] in this round, wherever it was given. */
fun GameState.hasImperialPoint(seat: SeatId): Boolean =
    score.grants.any { it.seat == seat && it.source == VpSource.Imperial && it.round == round.number }

/** The same point as [addPoints] gives, while [seat] plays the card that scores it, and once. */
fun GameState.scoreImperial(seat: SeatId): List<GameEvent> {
    val action = round.strategicAction?.takeIf { it.seat == seat } ?: return emptyList()
    val scores = setup.ruleset.strategyCard(action.card)?.scoresPoints == true
    return if (scores && !hasImperialPoint(seat)) addPoints(seat, setup.ruleset.imperial) else emptyList()
}

/**
 * One tap of the scoring grid: the seat scores the objective, or takes it back when it already has. [scored] is what the
 * screen showed, and nothing happens where that is no longer so.
 */
fun GameState.toggleScore(
    seat: SeatId,
    objective: ObjectiveId,
    scored: Boolean = hasScored(seat, objective),
): List<GameEvent> {
    val source = VpSource.Objective(objective)
    val held = score.grants.filter { it.seat == seat && it.source == source }
    if (held.isNotEmpty() != scored) return emptyList()
    if (held.isNotEmpty()) return revocations(held)
    val card = setup.ruleset.objective(objective)
    if (card == null || !isPlaying(seat)) return emptyList()
    val points = if (givesPlot(seat, card)) 0 else card.vp
    return listOf(VpGranted(nextGrant(), seat, source, points, capped = true, round = roundPutRight(source)))
}

/**
 * The earlier round a tick of [source] counts for, where it takes the place of the one just taken back; else null. Only
 * where it can hardly be a score of this round: right after the untick, in the same turn, and at a time when objectives
 * are not scored.
 */
private fun GameState.roundPutRight(source: VpSource.Objective): Int? {
    val scoring = round.phase == Phase.Status ||
        round.strategicAction?.card?.let(setup.ruleset::strategyCard)?.scoresPoints == true
    val unticked = score.unticked ?: return null
    val replaces = unticked.grant.source == source && unticked.phase == round.phase && unticked.turn == turnId()
    return unticked.grant.round.takeIf { replaces && !scoring && it < round.number }
}

/** Takes a public objective out of play, and the points scored on it with it. */
fun GameState.unreveal(objective: ObjectiveId): List<GameEvent> {
    if (objective !in score.revealed) return emptyList()
    val source = VpSource.Objective(objective)
    return revocations(score.grants.filter { it.source == source }) + ObjectiveRemoved(objective)
}

/** A count below the secrets already scored is raised to them. */
fun GameState.setSecretCount(seat: SeatId, count: Int): List<GameEvent> {
    if (seat(seat) == null || count < 0) return emptyList()
    val then = maxOf(count, ownSecrets(seat).size)
    val now = secretCount(seat)
    return if (then == now || (then > now && !isPlaying(seat))) emptyList() else listOf(SecretCountSet(seat, then))
}

/**
 * Points from one of the [addableSources], [sign] -1 for a source that costs them. A source whose value depends on
 * the game gives one point a time.
 */
fun GameState.addPoints(seat: SeatId, source: VpSourceId, sign: Int = 1): List<GameEvent> {
    val entry = addableSources().find { it.id == source }
    if (entry == null || !isPlaying(seat)) return emptyList()
    val from = when (source) {
        setup.ruleset.custodians -> VpSource.Custodians
        setup.ruleset.imperial -> VpSource.Imperial
        else -> VpSource.Named(source)
    }
    val points = when (val value = entry.vp) {
        is VpValue.Fixed -> value.points
        is VpValue.Varies -> 1
    }
    return listOf(VpGranted(nextGrant(), seat, from, points * sign, capped = true))
}

/**
 * Moves a point to [to], in one act, and with it the card it hangs on: the law, relic or planet that is with whoever has
 * the point.
 */
fun GameState.transferPoint(grant: GrantId, to: SeatId): List<GameEvent> {
    val moved = movePoint(grant, to)
    val held = score.grants.find { it.id == grant }?.takeIf { it.points > 0 && moved.isNotEmpty() } ?: return moved
    return moved + lawMovingWith(held, to) + cardMovingWith(held, to)
}

/** Moves the point alone, for an act that moves its card itself. */
internal fun GameState.movePoint(grant: GrantId, to: SeatId): List<GameEvent> {
    val held = score.grants.find { it.id == grant }
    if (held == null || held.seat == to || !isPlaying(to)) return emptyList()
    return revocations(listOf(held)) + VpGranted(nextGrant(), to, held.source, held.points, capped = true)
}

fun GameState.losePoint(grant: GrantId): List<GameEvent> = revocations(score.grants.filter { it.id == grant })

/**
 * Takes [grants] back one after the other. Only the one that would leave a seat a score and no grant says so, as an
 * older app cannot read past a line that does.
 */
internal fun GameState.revocations(grants: List<Grant>): List<VpRevoked> {
    var state = this
    return grants.map { grant ->
        val plain = VpRevoked(grant.id)
        val left = state.after(listOf(plain))
        val stranded = left.ledger(grant.seat).isEmpty() && left.score.sum(grant.seat) != 0
        val event = if (stranded) plain.copy(emptied = true) else plain
        state = state.after(listOf(event))
        event
    }
}

private fun GameState.grantFor(change: PointChange, clamp: Boolean): VpGranted? {
    if (seat(change.seat) == null || (change.points > 0 && !isPlaying(change.seat))) return null
    var points = change.points
    if (clamp) {
        val now = points(change.seat)
        points = shown(now + points) - now
        if (points == 0) return null
    }
    return VpGranted(nextGrant(), change.seat, change.source, points, capped = true)
}

/**
 * [seat] wins. The phase stays as it is, so that reopening simply continues. Nothing once the table could declare
 * others than the [choices] the screen offered.
 */
fun GameState.endGame(seat: SeatId, choices: WinnerChoices = winnerChoices()): List<GameEvent> =
    if (choices != winnerChoices() || isOver() || !isPlaying(seat)) emptyList() else listOf(GameEnded(seat))

/**
 * The table stops before the rules end the game, as when the evening is over, and [seat] wins: by the table's own tie
 * break, so whoever it is. Nothing once the standings are others than those [shown].
 */
fun GameState.stopGame(seat: SeatId, shown: List<Standing> = standings()): List<GameEvent> =
    if (shown != standings() || isOver() || !isPlaying(seat)) emptyList() else listOf(GameEnded(seat))

/** Takes the end back. */
fun GameState.reopenGame(): List<GameEvent> = if (isOver()) listOf(GameReopened) else emptyList()
