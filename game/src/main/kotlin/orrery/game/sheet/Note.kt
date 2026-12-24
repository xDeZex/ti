package orrery.game.sheet

import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.NoteSet
import orrery.game.log.GameState

/**
 * Replaces the seat's note, [from] the text the screen started from. Nothing when the note says that already, or when it
 * no longer says [from].
 */
fun GameState.setNote(seat: SeatId, text: String, from: String = sheet(seat).note): List<GameEvent> =
    if (sheet(seat).note != from || from == text) emptyList() else listOf(NoteSet(seat, text))
