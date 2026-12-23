package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

/** What came after the dice, in the order in which it came. */
@Serializable
sealed interface Reply {
    val side: Side

    /**
     * The owner of [side] took hits. [wasted] ones found no ship: they are gone, though a ship may join later.
     * [directHit]: only the sustained hit is left of the answer, and it stands whatever becomes of the dice.
     */
    @Serializable
    @SerialName("took")
    data class Took(override val side: Side, val losses: Losses, val wasted: Int = 0, val directHit: Boolean = false) :
        Reply

    /** A [play] on [side] that changed its ships or its hits. A ship it brought has the id [arrival], the next one more. */
    @Serializable
    @SerialName("played")
    data class Played(override val side: Side, val play: Play, val arrival: Int = 0) : Reply
}

/**
 * The last roll and all that came of it, until somebody rolls again. So long, all of it can still change: what a side
 * owes is never kept, but counted from the dice and the [replies]; and a reply that is taken back leaves the ships as
 * the others made them, starting from [attacker] and [defender].
 */
@Serializable
data class Exchange(
    /** The ships when it began. */
    val attacker: List<Squad>,
    val defender: List<Squad>,
    /** The place in [Fight.salvos] of its first one. */
    val firstSalvo: Int = 0,
    val replies: List<Reply> = emptyList(),
    /** Null until the hits are handed out. */
    val handedOut: HandedOut? = null,
) {
    internal fun began(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender
}

/** Where the battle stood when hits were handed out, and so where a later change to them leads back to. */
@Serializable
data class HandedOut(
    val round: Int,
    val retreating: Side?,
    /** What follows the hits. */
    val rest: List<FightStep>,
)

internal val Fight.exchanged: List<Salvo> get() = salvos.drop(exchange.firstSalvo)

/** The dice [side] has rolled in this very round, while they can still change. */
internal fun Fight.lying(side: Side): Salvo? = changeable(side)?.takeIf { it.round == round }

/** The [replies] on [side] played again from the start. */
internal fun Exchange.shipsNow(side: Side): List<Squad> =
    replies.filter { it.side == side }.fold(began(side)) { squads, reply ->
        when (reply) {
            is Reply.Took -> squads.map { it.after(reply.losses) }
            is Reply.Played -> squads.after(reply.play, reply.arrival)
        }
    }

/** All hits on [side], taken ones too: what the dice give, with what was added and cancelled since. */
internal fun Fight.hitsOn(side: Side): Hits {
    val rolled = Hits(free = exchanged.filter { it.side == side.enemy }.sumOf { it.hits })
    return exchange.replies.filterIsInstance<Reply.Played>().filter { it.side == side }.fold(rolled) { hits, reply ->
        when (val play = reply.play) {
            is Play.AddHits -> {
                val heavy = if (play.nonFighterFirst) play.hits else 0
                Hits(free = hits.free + play.hits - heavy, heavy = hits.heavy + heavy)
            }

            is Play.CancelHits -> {
                // The ones that leave the owner less choice go first.
                val heavy = minOf(hits.heavy, play.hits)
                Hits(free = maxOf(hits.free - (play.hits - heavy), 0), heavy = hits.heavy - heavy)
            }

            else -> hits
        }
    }
}

internal fun Fight.answers(side: Side): List<Reply.Took> =
    exchange.replies.filterIsInstance<Reply.Took>().filter { it.side == side }

private fun Fight.fighters(side: Side): Set<Int> = (exchange.began(side) + squads(side))
    .filter { it.card.type == UnitType.Fighter }.flatMap { it.ships }.map { it.id }.toSet()

/** What [side] has still to take, or null for nothing. */
private fun Fight.owed(side: Side): FightStep.TakeHits? {
    val answers = answers(side)
    val hits = hitsOn(side)
    val fighters = fighters(side)
    val gone = answers.sumOf { it.losses.hits + it.wasted }
    val byShips = answers.sumOf { took ->
        took.losses.sustained.count { it !in fighters } + took.losses.destroyed.count { it !in fighters }
    }
    val left = minOf(hits.total - gone, room(side))
    if (left <= 0) return null
    val heavy = if (hasNonFighter(side)) maxOf(hits.heavy - byShips, 0) else 0
    return FightStep.TakeHits(side, left, nonFighter = minOf(heavy, left))
}

internal fun Fight.owed(): List<FightStep.TakeHits> = Side.entries.mapNotNull(::owed)

private fun Fight.hasNonFighter(side: Side) = squads(side).any { it.card.type != UnitType.Fighter && it.standing > 0 }

/** The ships of [side] that sustained a hit of this exchange. None does so twice, though it be repaired. */
internal fun Fight.sustained(side: Side): Set<Int> = answers(side).flatMap { it.losses.sustained }.toSet()

/** The most hits [side] can take now. */
fun Fight.room(side: Side): Int {
    val spent = sustained(side)
    return squads(side).sumOf { squad ->
        val able = if (squad.card.abilities.sustainDamage) {
            squad.ships.filter {
                it.state == ShipState.Whole
            }
        } else {
            emptyList()
        }
        squad.standing + able.count { it.id !in spent }
    }
}

internal fun Fight.with(reply: Reply): Fight = copy(exchange = exchange.copy(replies = exchange.replies + reply))

/** With other [replies]: the ships follow from them. */
private fun Fight.replying(replies: List<Reply>): Fight {
    val changed = exchange.copy(replies = replies)
    return copy(
        exchange = changed,
        attacker = changed.shipsNow(Side.Attacker),
        defender = changed.shipsNow(Side.Defender),
    )
}

/** Takes back the last answers of a side that took more hits than there are now, for its owner to choose anew. */
internal fun Fight.withoutSurplus(): Fight = Side.entries.fold(this) { fight, side ->
    val taken = fight.answers(side).sumOf { it.losses.hits }
    val last = fight.exchange.replies.indexOfLast { it is Reply.Took && it.side == side && !it.directHit }
    if (taken <= fight.hitsOn(side).total || last < 0) {
        fight
    } else {
        fight.replying(fight.exchange.replies.filterIndexed { place, _ -> place != last }).withoutSurplus()
    }
}

/** Direct Hit on [ship]: it is lost, the hit it sustained stays so, and what else its owner answered is open again. */
internal fun Fight.directlyHit(play: Play.DirectHit): Fight {
    val last = exchange.replies.indexOfLast { it is Reply.Took && it.side == play.on }
    val kept = Reply.Took(play.on, Losses(sustained = setOf(play.ship)), directHit = true)
    val before = exchange.replies.toMutableList().also { it[last] = kept }
    return replying(before + Reply.Played(play.on, play))
}

/** The squads after a [play] on their ships. Ships that come with it are numbered from [arrival]. */
internal fun List<Squad>.after(play: Play, arrival: Int): List<Squad> = when (play) {
    is Play.DirectHit -> map { it.after(Losses(destroyed = setOf(play.ship))) }

    is Play.Destroy -> map { it.after(Losses(destroyed = play.ships)) }

    is Play.Damage -> map { it.after(Losses(sustained = play.ships)) }

    is Play.Repair -> map { squad ->
        squad.copy(
            ships = squad.ships.map {
                if (it.id in play.ships && it.state == ShipState.Damaged) it.copy(state = ShipState.Whole) else it
            },
        )
    }

    is Play.Remove -> map { squad -> squad.copy(ships = squad.ships.filter { it.id !in play.ships }) }
        .filter { it.ships.isNotEmpty() }

    is Play.Add -> with(play.card, List(play.count) { Ship(arrival + it) })

    else -> this
}

private fun List<Squad>.with(card: UnitProfile, ships: List<Ship>): List<Squad> = if (any { it.card == card }) {
    map { if (it.card == card) it.copy(ships = it.ships + ships) else it }
} else {
    (this + Squad(card, ships)).sortedWith(heaviestFirst)
}

/** The order in which squads stand. */
internal val heaviestFirst: Comparator<Squad> = compareBy(lossOrder.reversed()) { it.card }
