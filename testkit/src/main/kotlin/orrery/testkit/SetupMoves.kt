package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.FactionId
import orrery.game.PlayerColor
import orrery.game.SeatId
import orrery.game.event.EliminatedSet
import orrery.game.event.GameCreated
import orrery.game.event.RulesetEdited
import orrery.game.event.SeatEdited
import orrery.game.log.setEliminated
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.defaultSeats
import orrery.game.setup.editRuleset
import orrery.game.setup.recolorSeat
import orrery.game.setup.renameSeat
import orrery.game.setup.setFaction

fun Script.eliminate(seat: SeatId) = act { setEliminated(seat, true) }

internal val setupMoves = Moves(
    sensible = listOf(
        { random -> renameSeat(anySeat(random), "Player ${random.nextInt(1..9)}") },
        { random -> recolorSeat(anySeat(random), PlayerColor.entries.random(random)) },
        { random -> setFaction(anySeat(random), setup.ruleset.factions().random(random).id) },
        { random -> editRuleset(setup.ruleset.config.copy(vpTarget = if (random.nextBoolean()) 10 else 14)) },
        { random -> setEliminated(anySeat(random), random.nextInt(4) == 0) },
    ),
    senseless = listOf(
        // A second creation, or the first of a log that has lost its own.
        { random ->
            listOf(GameCreated(defaultSeats(SEAT_COUNTS.random(random)), strangeRuleset(random), strangeSeat(random)))
        },
        { random ->
            val faction = if (random.nextBoolean()) FactionId("nobody") else null
            listOf(SeatEdited(strangeSeat(random), "", PlayerColor.entries.random(random), faction))
        },
        { random -> listOf(RulesetEdited(strangeRuleset(random))) },
        { random -> listOf(EliminatedSet(strangeSeat(random), random.nextBoolean())) },
    ),
)

/** The target may be a damaged one. */
private fun strangeRuleset(random: Random) = BASE_GAME.copy(vpTarget = random.nextInt(-1..14))
