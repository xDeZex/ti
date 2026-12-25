package orrery.combat

import orrery.catalog.RollType

// What came of dice that lie on the table and can still change, for who tells it.

/** What was done to the hits of a salvo: so many [cancelled] and [added], and whether its dice count twice. */
data class HitChanges(val cancelled: Int, val added: Int, val isDoubled: Boolean)

/** What was done to the hits that [side] rolled, once its dice were counted; null where none of its dice can change. */
fun Fight.hitChanges(side: Side): HitChanges? {
    val salvo = changeable(side) ?: return null
    val onHits = exchange.replies.filterIsInstance<Reply.Played>().map { it.play }.filterIsInstance<Play.AddHits>()
    // The replies know no round, but the same plays do.
    val rounds = plays.filter { it.play is Play.AddHits }.takeLast(onHits.size).map { it.round }
    // Hits that came once the round was over are none of these dice, unless the battle went back to them.
    val added = onHits.zip(rounds).filter { (play, on) ->
        play.on == side.enemy && (on <= salvo.round || round <= salvo.round)
    }.sumOf { (play) -> play.hits } + if (salvo.roll == RollType.Combat) answeringHits(side.enemy) else 0
    // Also by a card that was chosen beforehand and that nobody plays.
    val cancelled = minOf(cancelled(side.enemy), salvo.hits + added)
    return HitChanges(cancelled, added, isDoubled = salvo.times == 2 && salvo.hits > 0)
}

/**
 * What a barrage came to: of its [hits] so many destroyed [fighters], others [damaged] these ships, and so many are
 * [lost]. Those are 0 while its owner still chooses what to damage.
 */
data class BarrageOutcome(val hits: Int, val fighters: Int, val damaged: Set<Int>, val lost: Int)

/**
 * What the barrage against [side] came to, once it has: its fighters go first, and hits that find no ship are lost.
 *
 * Every card that cancels hits counts against the barrage here. [barrageOn] has it answer hits that a card added first,
 * so there the two differ.
 */
fun Fight.barrageOutcome(side: Side): BarrageOutcome? {
    val salvo = changeable(side.enemy)?.takeIf { it.roll == RollType.AntiFighterBarrage } ?: return null
    val pending = steps.any {
        (it is FightStep.Roll && it.roll == RollType.AntiFighterBarrage) ||
            (it is FightStep.Settle && it.effect == Aftermath.Barrage)
    }
    if (pending) return null
    val hits = exchange.replies.filterIsInstance<Reply.Played>().filter { it.side == side }.map { it.play }
        .filterIsInstance<Play.CancelHits>().fold(salvo.hits) { left, play -> maxOf(left - play.hits, 0) }

    fun gone(effect: Aftermath) = exchange.replies.filterIsInstance<Reply.Followed>()
        .filter { it.side == side && it.effect == effect }.flatMap { it.ships }.toSet()
    val fighters = gone(Aftermath.Barrage).size
    val damaged = gone(Aftermath.Raid)
    val raids = steps.any { it is FightStep.Choose && it.effect == Aftermath.Raid && it.on == side }
    val lost = if (raids) 0 else maxOf(hits - fighters - damaged.size, 0)
    return BarrageOutcome(hits, fighters, damaged, lost)
}
