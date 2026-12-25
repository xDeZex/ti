package orrery.game.agenda

import orrery.catalog.AgendaId
import orrery.catalog.AgendaType
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.AgendaResolved
import orrery.game.event.EliminatedSet
import orrery.game.event.GameEvent
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.SpeakerSet
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.GameState

/**
 * What a vote led to, worked out from the acts and never saved. [card] and [type] are what was voted on: for a second
 * vote typed in by hand, those of the law called back. [law] is the one it put in play, under the id that law has now,
 * and [points] are those given for it, also when they were taken back since. [speaker] had the token before the vote,
 * which was held at these [scores] with these seats [playing]; once the token has [moved] for another reason, it no longer follows the vote.
 */
data class VoteEffect(
    val card: AgendaId? = null,
    val type: AgendaType = AgendaType.Directive,
    val law: LawId? = null,
    val points: Set<GrantId> = emptySet(),
    val speaker: SeatId? = null,
    val scores: Map<SeatId, Int> = emptyMap(),
    val playing: List<SeatId> = emptyList(),
    val moved: Boolean = false,
)

/**
 * This, once an act of [events] done in [before] is over: the laws and points it gave belong to the vote it resolved,
 * or to the one whose law or points it moves or puts right. A point that takes the place of another, as one that is
 * moved does, belongs where that one did; what a vote gives is always its own. The speaker token follows no vote but
 * that one from here on, and none at all where an elimination moves it.
 */
internal fun AgendaState.following(before: GameState, events: List<GameEvent>): AgendaState {
    val enacted = events.filterIsInstance<LawEnacted>().singleOrNull()
    val granted = events.filterIsInstance<VpGranted>()
    val token = events.any { it is SpeakerSet }
    if (enacted == null && granted.isEmpty() && !token) return this
    val revoked = events.filterIsInstance<VpRevoked>().map { it.grant }.toSet()
    val resolves = events.any { it is AgendaResolved }
    val replaced = before.score.grants.filter { it.id in revoked && !resolves }
    val byLaw = voteOf(before.agenda, events, enacted)
    // Without a law the points tell: those taken back, or a rider's given along with the token, which only a vote does.
    val at = if (byLaw >= 0 || resolves) {
        byLaw
    } else {
        resolved.indexOfLast { it.effect.points.any(revoked::contains) || (token && granted.any(it::hasRiderFor)) }
    }
    val moved = resolved.map { vote ->
        val sources = replaced.filter { it.id in vote.effect.points }.map { it.source }
        granted.filter { it.source in sources }.map { it.grant }.toSet()
    }
    val moves = moved.flatten().toSet()
    // Where only a point taken back tells the vote, one entered by hand may be in the same act.
    val own = granted.filter { it.grant !in moves && (byLaw >= 0 || (at >= 0 && resolved[at].hasRiderFor(it))) }
        .map { it.grant }.toSet()
    val speakerOf = at.takeIf { events.none { event -> event is EliminatedSet } }
    return copy(
        resolved = resolved.mapIndexed { index, vote ->
            val effect = vote.effect.copy(
                law = enacted?.law?.takeIf { index == at } ?: vote.effect.law,
                points = vote.effect.points + moved[index] + if (index == at) own else emptySet(),
                moved = vote.effect.moved || (token && index != speakerOf),
            )
            if (effect == vote.effect) vote else vote.copy(effect = effect)
        },
    )
}

private fun Resolution.hasRiderFor(point: VpGranted) =
    agenda.riders.any { it.seat == point.seat && it.point() == point.source }

/** Which of the votes the act of [events] resolves, or puts right; -1 for none. */
private fun AgendaState.voteOf(before: AgendaState, events: List<GameEvent>, enacted: LawEnacted?): Int {
    if (events.any { it is AgendaResolved }) return if (resolved.size > before.resolved.size) resolved.lastIndex else -1
    val removed = events.filterIsInstance<LawRemoved>().map { it.law }
    val byLaw = resolved.indexOfLast { it.effect.law in removed }
    if (byLaw >= 0 || enacted == null) return byLaw
    val inPlay = before.laws.map { it.id }
    return resolved.indexOfLast { it.name.equals(enacted.name, ignoreCase = true) && it.effect.law !in inPlay }
}
