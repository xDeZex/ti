package orrery.game.round

import orrery.catalog.StrategyCard
import orrery.game.SeatId
import orrery.game.log.GameState

/** The strategy cards [seat] can play on its turn: one strategic action a turn. */
fun GameState.playableCards(seat: SeatId): List<StrategyCard> =
    if (round.playedThisTurn) emptyList() else unplayedCards(seat)
