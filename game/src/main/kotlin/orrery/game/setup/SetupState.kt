package orrery.game.setup

import orrery.catalog.Box
import orrery.catalog.Catalog
import orrery.catalog.DEFAULT_VP_TARGET
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.event.EliminatedSet
import orrery.game.event.GameCreated
import orrery.game.event.RulesetEdited
import orrery.game.event.SeatEdited
import orrery.game.event.SetupEvent
import orrery.game.log.GameState

/**
 * [seats] stand in table order, so a seat's id is its index. [firstSpeaker] held the token when the game began; who
 * holds it now is the query `speaker()`. [eliminated] seats keep their place and history and take no further part.
 */
data class SetupState(
    val seats: List<Seat>,
    val firstSpeaker: SeatId,
    val ruleset: Ruleset,
    val eliminated: Set<SeatId> = emptySet(),
) {
    companion object {
        internal fun initial(catalog: Catalog) = SetupState(
            seats = emptyList(),
            firstSpeaker = SeatId(0),
            ruleset = Ruleset(
                RulesetConfig(false, false, vpTarget = DEFAULT_VP_TARGET, galacticEvents = emptySet()),
                catalog,
            ),
        )
    }
}

internal fun reduce(state: GameState, event: SetupEvent, at: Long): SetupState = when (event) {
    is GameCreated -> if (state.setup.seats.isEmpty()) created(state.setup, event) else state.setup

    is SeatEdited -> state.setup.copy(
        seats = state.setup.seats.map {
            if (it.id ==
                event.seat
            ) {
                event.applied()
            } else {
                it
            }
        },
    )

    is RulesetEdited -> if (state.setup.seats.isEmpty()) {
        state.setup
    } else {
        state.setup.copy(ruleset = state.setup.ruleset.playing(event.ruleset))
    }

    is EliminatedSet -> when {
        state.seat(event.seat) == null -> state.setup
        event.eliminated -> state.setup.copy(eliminated = state.setup.eliminated + event.seat)
        else -> state.setup.copy(eliminated = state.setup.eliminated - event.seat)
    }
}

private fun SeatEdited.applied() = Seat(seat, name, color, faction)

/** This ruleset changed to [config]. A damaged file may hold a target no score can be kept to. */
internal fun Ruleset.playing(config: RulesetConfig): Ruleset =
    with(config.copy(vpTarget = config.vpTarget.coerceAtLeast(1)))

private fun created(setup: SetupState, event: GameCreated) = SetupState(
    seats = event.seats.mapIndexed { index, seat -> seat.copy(id = SeatId(index)) },
    firstSpeaker = event.speaker.takeIf { it.index in event.seats.indices } ?: SeatId(0),
    ruleset = setup.ruleset.playing(event.ruleset),
)

internal fun summarize(state: GameState, event: SetupEvent): String = when (event) {
    is GameCreated -> "Game started"

    is SeatEdited -> state.seatChange(event)

    is RulesetEdited -> state.rulesetChange(event)

    is EliminatedSet -> "${state.nameOf(
        event.seat,
    )} ${if (event.eliminated) "is eliminated" else "is in the game again"}"
}

private fun GameState.seatChange(event: SeatEdited): String {
    val before = seat(event.seat) ?: return ""
    val faction = event.faction?.let { setup.ruleset.faction(it)?.name ?: it.value }
    return listOfNotNull(
        "${before.name} is now ${event.name}".takeIf { event.name != before.name },
        "${event.name} is now ${event.color.name.lowercase()}".takeIf { event.color != before.color },
        (faction?.let { "${event.name} plays $it" } ?: "${event.name} has no faction")
            .takeIf { event.faction != before.faction },
    ).joinToString()
}

private fun GameState.rulesetChange(event: RulesetEdited): String {
    val old = setup.ruleset.config
    val new = event.ruleset
    fun box(box: Box, had: Boolean, has: Boolean) =
        "${box.label} ${if (has) "added" else "removed"}".takeIf { had != has }
    return listOfNotNull(
        box(Box.ProphecyOfKings, old.pok, new.pok),
        box(Box.ThundersEdge, old.thundersEdge, new.thundersEdge),
        "Playing to ${new.vpTarget} VP".takeIf { old.vpTarget != new.vpTarget },
        "Galactic events changed".takeIf { old.galacticEvents != new.galacticEvents },
    ).joinToString()
}
