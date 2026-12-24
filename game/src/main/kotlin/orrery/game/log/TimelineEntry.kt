package orrery.game.log

import orrery.catalog.Catalog

/**
 * One live act as the timeline lists it.
 *
 * @property round the round it was done in; for the act that begins a round, that one
 * @property text what [summary] says of it, in the state it was done in
 * @property undoes how many acts a rewind to here withdraws: those done after this one, so none for the latest
 */
data class TimelineEntry(val act: Act, val round: Int, val text: String, val undoes: Int)

/**
 * The live [acts], newest first. A rewind to an entry withdraws exactly the [TimelineEntry.undoes] entries listed
 * before it. One pass: each act is folded onto the state the earlier ones left.
 */
fun timeline(catalog: Catalog, acts: List<Act>): List<TimelineEntry> {
    var state = GameState.initial(catalog)
    return acts.mapIndexed { index, act ->
        val before = state
        state += act
        TimelineEntry(act, state.round.number, summary(before, act), undoes = acts.lastIndex - index)
    }.asReversed()
}
