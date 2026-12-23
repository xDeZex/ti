package orrery.game.round

import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.log.GameState

/** The active seat's turn ends. Nothing when nobody is active. */
fun GameState.endTurn(): List<GameEvent> = listOfNotNull(activeSeat()?.let(::TurnEnded))

/** The active seat passes. */
fun GameState.pass(): List<GameEvent> = listOfNotNull(activeSeat()?.let(::Passed))

/** On to the next round, straight into its action phase until there are strategy cards to pick. */
fun nextRound(): List<GameEvent> = listOf(PhaseEntered(Phase.Strategy), PhaseEntered(Phase.Action))
