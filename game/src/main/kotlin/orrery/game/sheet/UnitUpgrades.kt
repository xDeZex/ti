package orrery.game.sheet

import orrery.catalog.UnitType
import orrery.game.SeatId
import orrery.game.log.GameState

/** The kinds of unit the seat has upgraded, by the technologies it owns. */
fun GameState.upgradedUnits(seat: SeatId): Set<UnitType> = ownedTechs(seat)
    .mapNotNull { setup.ruleset.technology(it)?.unitId?.let(setup.ruleset::unit) }
    // A war sun's technology unlocks the unit, it upgrades nothing.
    .filter { it.upgradesFrom != null }
    .map { it.type }
    .toSet()

/** Whether anyone has recorded technology on the seat's sheet, beyond what its faction starts with. */
fun GameState.tracksTech(seat: SeatId): Boolean = sheet(seat).let { it.gained.isNotEmpty() || it.lost.isNotEmpty() }
