package orrery.game.log

import orrery.catalog.Catalog
import orrery.game.agenda.advise as adviseAgenda
import orrery.game.agenda.following
import orrery.game.agenda.handover
import orrery.game.agenda.reduce as reduceAgenda
import orrery.game.agenda.summarize as summarizeAgenda
import orrery.game.agenda.told
import orrery.game.clock.advise as adviseClock
import orrery.game.clock.reduce as reduceClock
import orrery.game.clock.replay
import orrery.game.clock.saidOfBattle
import orrery.game.clock.summarize as summarizeClock
import orrery.game.clock.takeIn
import orrery.game.event.AgendaEvent
import orrery.game.event.ClockEvent
import orrery.game.event.FrontierEvent
import orrery.game.event.GameEvent
import orrery.game.event.RoundEvent
import orrery.game.event.ScoreEvent
import orrery.game.event.SetupEvent
import orrery.game.event.SheetEvent
import orrery.game.frontier.advise as adviseFrontier
import orrery.game.frontier.reduce as reduceFrontier
import orrery.game.frontier.summarize as summarizeFrontier
import orrery.game.round.advise as adviseRound
import orrery.game.round.reduce as reduceRound
import orrery.game.round.summarize as summarizeRound
import orrery.game.score.advise as adviseScore
import orrery.game.score.reduce as reduceScore
import orrery.game.score.summarize as summarizeScore
import orrery.game.setup.advise as adviseSetup
import orrery.game.setup.reduce as reduceSetup
import orrery.game.setup.summarize as summarizeSetup
import orrery.game.sheet.advise as adviseSheet
import orrery.game.sheet.reduce as reduceSheet
import orrery.game.sheet.reseat
import orrery.game.sheet.summarize as summarizeSheet
import orrery.game.sheet.toTell

/** The state after [acts]. Total: an event that makes no sense where it stands changes nothing. */
fun fold(catalog: Catalog, acts: List<Act>): GameState = acts.fold(GameState.initial(catalog), GameState::plus)

/**
 * The state [log] has come to. Unlike its live acts alone it also knows the breaks that were taken back, and the turn
 * timer's time around undo and redo.
 */
fun fold(catalog: Catalog, log: GameLog): GameState = replay(catalog, log)

/** The state after one more act; gives the same as folding the whole log again. */
operator fun GameState.plus(act: Act): GameState =
    act.events.fold(copy(clock = takeIn(this, act))) { state, event -> state.after(event, act.at) }
        .let { it.copy(agenda = it.agenda.following(this, act.events)) }

/** The state once [events] are done too; for a command that has to know what they lead to. */
internal fun GameState.after(events: List<GameEvent>): GameState =
    events.fold(this) { state, event -> state.after(event, at = 0) }

private fun GameState.after(event: GameEvent, at: Long): GameState = when (event) {
    is SetupEvent -> copy(setup = reduceSetup(this, event, at), sheets = reseat(this, event))
    is RoundEvent -> copy(round = reduceRound(this, event, at))
    is ScoreEvent -> copy(score = reduceScore(this, event, at))
    is AgendaEvent -> copy(agenda = reduceAgenda(this, event, at))
    is SheetEvent -> copy(sheets = reduceSheet(this, event, at))
    is FrontierEvent -> copy(frontier = reduceFrontier(this, event, at))
    is ClockEvent -> copy(clock = reduceClock(this, event, at))
}

/** A warning about an act that looks against the rules. The app shows it with an "anyway"; it never blocks. */
data class Advice(val code: String, val text: String)

/** What speaks against doing [events] in [state], before they are done. Empty means fine. */
fun advise(state: GameState, events: List<GameEvent>): List<Advice> =
    alongside(state, events, at = 0) { before, event ->
        when (event) {
            is SetupEvent -> adviseSetup(before, event)
            is RoundEvent -> adviseRound(before, event)
            is ScoreEvent -> adviseScore(before, event)
            is AgendaEvent -> adviseAgenda(before, event)
            is SheetEvent -> adviseSheet(before, event)
            is FrontierEvent -> adviseFrontier(before, event)
            is ClockEvent -> adviseClock(before, event)
        }
    }.flatten().distinct()

/** "Ben ended turn". [state] is the one the act was done in. A family may leave an event unsaid with "". */
fun summary(state: GameState, act: Act): String {
    saidOfBattle(act.events)?.let { return it }
    val handover = state.handover(act.events)
    return alongside(state, act.events.toTell(), act.at) { before, event ->
        when (event) {
            is SetupEvent -> summarizeSetup(before, event)
            is RoundEvent -> summarizeRound(before, event)
            is ScoreEvent -> summarizeScore(before, event)
            is AgendaEvent -> before.told(event, handover) ?: summarizeAgenda(before, event)
            is SheetEvent -> summarizeSheet(before, event)
            is FrontierEvent -> summarizeFrontier(before, event)
            is ClockEvent -> summarizeClock(before, event)
        }
    }.filter { it.isNotEmpty() }.joinToString(", ")
}

/** Each event of one act together with the state it meets, which includes the events before it. */
private fun <T> alongside(
    state: GameState,
    events: List<GameEvent>,
    at: Long,
    look: (GameState, GameEvent) -> T,
): List<T> {
    var before = state
    return events.map { event -> look(before, event).also { before = before.after(event, at) } }
}
