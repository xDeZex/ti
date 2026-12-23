package orrery.game.sheet

import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.NoteSet
import orrery.game.log.GameState

/** Replaces the seat's note; nothing when it says that already. */
fun GameState.setNote(seat: SeatId, text: String): List<GameEvent> =
    if (sheet(seat).note == text) emptyList() else listOf(NoteSet(seat, text))
