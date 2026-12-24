package orrery.combat

import orrery.catalog.CombatEffect
import orrery.catalog.RollType
import orrery.catalog.UnitType

/** An answer among the [Reply]s of a side: the [hits] it took, and how many it could have taken beyond that. */
internal data class Answer(val took: Reply.Took, val hits: Int, val idle: Int, val isPossible: Boolean)

/**
 * The units of a side and the hits on it, as the dice and the replies left them one after the other. So an answer takes
 * only hits that were there when it came, and what is added later is owed on top.
 */
internal data class Tally(
    val units: List<Squad>,
    /** Hits of a barrage. They find only fighters, and nobody takes them: they settle by themselves. */
    val barrage: Int = 0,
    /** Hits that the owner has yet to take. */
    val open: Hits = Hits(0),
    /** Hits that found no ship. They do not wait for one that joins later. */
    val wasted: Int = 0,
    /** Hits that cards have cancelled. */
    val cancelled: Int = 0,
    /** By their place among the replies. */
    val answers: Map<Int, Answer> = emptyMap(),
) {
    /** The hits that a card can still cancel. What Direct Hit has answered stands. */
    val cancellable: Int get() = barrage + open.total + wasted + answers.values.filterNot { it.took.directHit }
        .sumOf { it.hits }

    internal fun hitBy(salvo: Salvo): Tally = if (salvo.roll == RollType.AntiFighterBarrage) {
        copy(barrage = barrage + salvo.hits)
    } else {
        val (heavy, free) = salvo.dice.partition { it.nonFighterFirst }
        copy(
            open = Hits(
                free = open.free + free.sumOf { it.worth } * salvo.times,
                heavy = open.heavy + heavy.sumOf { it.worth } * salvo.times,
            ),
        )
    }

    /** Hits that no die of a salvo shows. */
    internal fun hitBy(more: Int): Tally = copy(open = open.copy(free = open.free + more))

    /** Hits on a side that has nothing in the fight are for nobody. */
    internal fun withoutTarget(field: Battlefield): Tally = if (units.any {
            field.fights(it.card) && it.standing > 0
        }
    ) {
        this
    } else {
        copy(open = Hits(0), wasted = wasted + open.total)
    }

    internal fun added(play: Play.AddHits): Tally {
        val heavy = if (play.nonFighterFirst) play.hits else 0
        return copy(open = Hits(free = open.free + play.hits - heavy, heavy = open.heavy + heavy))
    }

    /**
     * [play] with no more than what it can cancel now, where some hits have had their answer already. So it is not
     * spent on those when an answer is taken back later. Before that it is for all that these dice may yet make.
     */
    internal fun answeredBy(play: Play.CancelHits): Play.CancelHits {
        val isFirst = barrage == 0 && answers.values.sumOf { it.hits } == 0
        val within = if (open.total > 0) open.total else cancellable
        return if (isFirst) play else play.copy(hits = minOf(play.hits, within))
    }

    /**
     * A card answers the hits that are open, those first that leave the owner less choice, and what it could cancel
     * beyond them is lost. Only when none is open it reaches back: to a barrage's hits, and to the taken ones last.
     */
    internal fun cancelled(hits: Int): Tally {
        if (open.total > 0) {
            val heavy = minOf(open.heavy, hits)
            val free = minOf(open.free, hits - heavy)
            return copy(
                open = Hits(free = open.free - free, heavy = open.heavy - heavy),
                cancelled = cancelled + heavy + free,
            )
        }
        val ofBarrage = minOf(barrage, hits)
        val gone = minOf(wasted, hits - ofBarrage)
        var left = hits - ofBarrage - gone
        val taken = answers.toMutableMap()
        for ((place, answer) in answers.entries.sortedByDescending { it.key }) {
            val back = if (answer.took.directHit) 0 else minOf(answer.hits, left)
            taken[place] = answer.copy(hits = answer.hits - back, idle = answer.idle + back)
            left -= back
        }
        return copy(
            barrage = barrage - ofBarrage,
            wasted = wasted - gone,
            cancelled = cancelled + hits - left,
            answers = taken,
        )
    }
}

/** The salvos of the exchange are counted from where they were rolled, and changes to their dice with them. */
internal fun Fight.tally(side: Side): Tally {
    val replies = exchange.replies
    val salvos = exchanged.filter { it.side == side.enemy }.groupBy { it.after }
    return (0..replies.size).fold(Tally(exchange.units(side))) { before, place ->
        val answered = if (place == placeOfAnswer) answeringHits(side) else 0
        val now = salvos[place].orEmpty().fold(before, Tally::hitBy).hitBy(answered).withoutTarget(field)
        when (val reply = replies.getOrNull(place)) {
            null -> now
            else -> if (reply.side == side) after(now, place, reply) else now.hitBy(thrownBack(reply))
        }.withoutTarget(field)
    }
}

private fun Fight.after(tally: Tally, place: Int, reply: Reply): Tally {
    val next = tally.copy(units = tally.units.after(reply))
    return when (reply) {
        is Reply.Followed -> next

        is Reply.Played -> when (val play = reply.play) {
            is Play.AddHits -> next.added(play)
            is Play.CancelHits -> next.cancelled(play.hits)
            else -> next
        }

        is Reply.Took -> {
            val losses = reply.losses
            val fighters = tally.units.filter {
                it.card.type == UnitType.Fighter
            }.flatMap { it.ships }.map { it.id }.toSet()
            val byOthers = absorbed(reply.side, Losses(losses.sustained - fighters, losses.destroyed - fighters))
            val absorbed = absorbed(reply.side, losses)
            val hits = minOf(absorbed, tally.open.total)
            val left = tally.open.total - hits
            val heavy = minOf(maxOf(tally.open.heavy - byOthers, 0), left)
            val answer = Answer(reply, hits, absorbed - hits, tally.units.canTake(losses))
            next.copy(open = Hits(free = left - heavy, heavy = heavy), answers = tally.answers + (place to answer))
        }
    }
}

private fun List<Squad>.canTake(losses: Losses): Boolean {
    val ships = flatMap { it.ships }.filter { it.stands }
    return ships.map { it.id }.containsAll(losses.destroyed) &&
        ships.filter { it.state == ShipState.Whole }.map { it.id }.containsAll(losses.sustained)
}

/** The hits on [side] that its owner has yet to take. */
internal fun Fight.openHits(side: Side): Int = tally(side).open.total

/** How many hits on [side] cards have cancelled since the last roll, by hand or by themselves. */
fun Fight.cancelled(side: Side): Int = tally(side).cancelled

/** The hits of a barrage on [side]. */
internal fun Fight.barrageOn(side: Side): Int = tally(side).barrage

/** What [side] has still to take, or null for nothing. */
internal fun Fight.owed(side: Side): FightStep.TakeHits? {
    val open = tally(side).open
    val hits = minOf(open.total, room(side))
    val others = squads(side).any { it.card.type != UnitType.Fighter && it.standing > 0 }
    return if (hits <=
        0
    ) {
        null
    } else {
        FightStep.TakeHits(side, hits, nonFighter = if (others) minOf(open.heavy, hits) else 0)
    }
}

internal fun Fight.owed(): List<FightStep.TakeHits> = Side.entries.mapNotNull(::owed)

/** The hits that one use of Sustain Damage cancels for [side]. */
internal fun Fight.perSustain(side: Side): Int = powers(side).effect<CombatEffect.SustainCancels>()?.value?.fixed ?: 1

/** The hits that [side] takes with [losses]. The last ship to sustain may cancel more than there are. */
fun Fight.absorbed(side: Side, losses: Losses): Int = losses.sustained.size * perSustain(side) + losses.destroyed.size

/** Whether [losses] of [side] have a ship too many when they take [over] hits more than there are. */
private fun Fight.exceeds(side: Side, losses: Losses, over: Int) =
    (losses.destroyed.isNotEmpty() && over >= 1) || (losses.sustained.isNotEmpty() && over >= perSustain(side))

/** Whether [losses] give up more than the [FightStep.TakeHits] that is due asks for. */
fun Fight.isTooMuch(losses: Losses): Boolean {
    val due = step as? FightStep.TakeHits ?: return true
    // An answer against the rules can take hits for which there would be no room.
    val hits = maxOf(due.hits, openHits(due.side))
    return exceeds(due.side, losses, over = absorbed(due.side, losses) - hits)
}

/** A battle whose answers all fit its hits. [reopens]: one was taken back that something else had followed from. */
internal data class Fitting(val fight: Fight, val reopens: Boolean)

/**
 * Takes back the last answer that took more hits than there are now, for its owner to choose anew, and so on until none
 * does.
 */
internal fun Fight.fitting(): Fitting {
    val place = Side.entries.mapNotNull { side ->
        tally(side).answers.entries.lastOrNull { (_, answer) ->
            !answer.took.directHit &&
                (!answer.isPossible || exceeds(side, answer.took.losses, over = answer.idle))
        }?.key
    }.maxOrNull() ?: return Fitting(this, reopens = false)
    val settled = isSettled(place)
    val without = replying(exchange.replies.filterIndexed { at, _ -> at != place }).fitting()
    return without.copy(reopens = without.reopens || settled)
}

/** Whether the battle has gone on from the answer at [place] to what follows the hits. */
internal fun Fight.isSettled(place: Int): Boolean {
    val answer = exchange.replies[place] as Reply.Took
    return answer.round < fought || exchange.replies.drop(place + 1).any { it is Reply.Followed }
}
