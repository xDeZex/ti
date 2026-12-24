package orrery.game.round

import orrery.catalog.ObjectiveId
import orrery.game.event.GameEvent
import orrery.game.log.GameState
import orrery.game.score.reveal

/**
 * The reveal step in one act: the card is turned up and the step is done, so that one undo takes back both. Nothing for
 * a card that is face up already.
 */
fun GameState.turnUp(card: ObjectiveId, faceUp: Int = score.revealed.size): List<GameEvent> {
    val revealed = reveal(card, faceUp)
    // The deck's last card brings the step with it already.
    return if (revealed.isEmpty()) revealed else (revealed + finishStep(StatusStep.RevealObjective)).distinct()
}
