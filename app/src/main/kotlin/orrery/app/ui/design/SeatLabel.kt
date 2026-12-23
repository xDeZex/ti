package orrery.app.ui.design

import orrery.game.Seat
import orrery.game.log.GameState
import orrery.game.setup.isEliminated

/** The seat's name where there is only room for one line of text, as on a button or a chip. */
fun GameState.label(seat: Seat): String = if (isEliminated(seat.id)) "${seat.name} · eliminated" else seat.name
