package orrery.app.ui.agenda

import orrery.catalog.FactionId
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script

private val NAMES = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn")

/** A game in which Ben plays the faction that casts no votes. */
internal fun withNekro(seats: Int, play: Script.() -> Unit): Script {
    val players = defaultSeats(seats).map {
        it.copy(name = NAMES[it.id.index], faction = FactionId("nekro").takeIf { _ -> it.id == BEN })
    }
    return Script(createGame(players, BASE_GAME, ANNA)).apply(play)
}
