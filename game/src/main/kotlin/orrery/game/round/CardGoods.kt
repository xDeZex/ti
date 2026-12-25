package orrery.game.round

import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.setup.seat

/** One more on each card left over, once: when the picking ends. */
internal fun GameState.tradeGoodsAfterPicks(): Map<StrategyCardId, Int> =
    if (round.phase != Phase.Strategy || round.picks.isEmpty()) {
        round.tradeGoods
    } else {
        setup.ruleset.strategyCards().map { it.id }.filter { it !in round.picks }
            .associateWith { (round.tradeGoods[it] ?: 0) + 1 }
    }

/** The cards after [holders], with the trade goods they would carry had they been picked so in the first place. */
internal fun GameState.cardsSet(holders: Map<StrategyCardId, SeatId?>): RoundState {
    val cards = setup.ruleset.strategyCards().map { it.id }
    val picks = round.picks.toMutableMap()
    holders.filterKeys { it in cards }.forEach { (card, seat) ->
        if (seat == null) {
            picks -= card
        } else if (seat(seat) != null) {
            picks[card] = seat
        }
    }
    if (picks == round.picks) return round
    val added = round.goodsAdded(round.picks)
    val before = cards.associateWith {
        if (it in round.picks) round.taken[it] ?: 0 else maxOf((round.tradeGoods[it] ?: 0) - added, 0)
    }.filterValues { it > 0 }
    val lying = cards.filter { it !in picks }
        .associateWith { (before[it] ?: 0) + round.goodsAdded(picks) }
        .filterValues { it > 0 }
    return round.copy(
        picks = picks,
        pickers = round.pickersAfter(picks),
        tradeGoods = round.tradeGoods - cards.toSet() + lying,
        taken = before.filterKeys { it in picks },
    )
}

/** The pickers once the cards are held as in [after]. A card its holder has in place of another is the same pick. */
private fun RoundState.pickersAfter(after: Map<StrategyCardId, SeatId>): Map<StrategyCardId, SeatId> {
    val instead = (after.keys - picks.keys).mapNotNull { card ->
        val wrong = (picks.keys - after.keys).find { picks[it] == after[card] }
        pickers[wrong]?.let { card to it }
    }
    return pickers.filterKeys { it in after } + instead
}

/** What each card left over got when the picking ended: nothing before that, nor where nobody had picked. */
private fun RoundState.goodsAdded(picks: Map<StrategyCardId, SeatId>) =
    if (phase == Phase.Strategy || picks.isEmpty()) 0 else 1
