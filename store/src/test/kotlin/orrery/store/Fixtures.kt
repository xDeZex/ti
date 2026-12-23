package orrery.store

import orrery.game.GameId
import orrery.game.log.Act
import orrery.game.log.GameLog

/** Writes [log] as the app does: the game with its first act, then record by record. */
internal fun GameFiles.save(id: GameId, log: GameLog) {
    create(id, log.records.first() as Act)
    log.records.drop(1).forEach { append(id, it) }
}
