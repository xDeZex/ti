package orrery.game.log

import orrery.game.event.GameEvent

/**
 * What one tap asks for: the events it makes of the state it meets. A screen hands over the command, not the events,
 * so that two quick taps do not both act on the state that was last drawn.
 */
typealias Command = GameState.() -> List<GameEvent>
