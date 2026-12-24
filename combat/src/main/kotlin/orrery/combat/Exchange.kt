package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

/** What came after the dice, in the order in which it came. */
@Serializable
sealed interface Reply {
    val side: Side

    /**
     * The owner of [side] took hits in this [round], 0 for those of space cannon before the first. [directHit]: only
     * the sustained hit is left of the answer, and it stands whatever becomes of the dice.
     */
    @Serializable
    @SerialName("took")
    data class Took(override val side: Side, val losses: Losses, val directHit: Boolean = false, val round: Int = 1) :
        Reply

    /** A [play] on [side] that changed its ships or its hits. A ship it brought has the id [arrival], the next one more. */
    @Serializable
    @SerialName("played")
    data class Played(override val side: Side, val play: Play, val arrival: Int = 0) : Reply

    /**
     * An [effect] worked on [ships] by itself or by choice, or found none. It is worked out anew when the hits before
     * it change.
     */
    @Serializable
    @SerialName("followed")
    data class Followed(override val side: Side, val effect: Aftermath, val ships: Set<Int>) : Reply
}

/**
 * The last roll and all that came of it, until somebody rolls again. So long, all of it can still change: what a side
 * owes is never kept, but counted from the dice and the [replies]; and a reply that is taken back leaves the ships as
 * the others made them, starting from [attacker] and [defender].
 */
@Serializable
data class Exchange(
    /** The ships when it began, and what they carry. */
    val attacker: List<Squad>,
    val defender: List<Squad>,
    /** The place in [Fight.salvos] of its first one. */
    val firstSalvo: Int = 0,
    val replies: List<Reply> = emptyList(),
    /** Null until the hits are handed out. */
    val handedOut: HandedOut? = null,
    /** The round it began in, or 0 when that was before the first. */
    val round: Int = 1,
    /** The ships that had sustained in that round by then. */
    val sustained: Map<Side, Set<Int>> = emptyMap(),
) {
    /**
     * The round that its dice go by. The bombardment before a landing is not in the first one: another can end that, and
     * must not show the same faces.
     */
    internal fun roundOf(salvo: Salvo): Int = if (salvo.roll == RollType.Bombardment) round else salvo.round

    internal fun units(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender

    /** The units of [side] after the first so many [replies], played again from the start. */
    internal fun unitsAfter(side: Side, replies: Int = this.replies.size): List<Squad> =
        this.replies.take(replies).filter { it.side == side }.fold(units(side)) { squads, reply -> squads.after(reply) }
}

/** Where the battle stood when hits were handed out, and so where a later change to them leads back to. */
@Serializable
data class HandedOut(
    val round: Int,
    val retreating: Side?,
    /** What follows the hits. */
    val rest: List<FightStep>,
    /** How many replies there were by then. */
    val replies: Int = 0,
)

/** The units [side] began the current exchange with. */
internal fun Fight.began(side: Side): List<Squad> = exchange.units(side).filter { field.fights(it.card) }

internal val Fight.exchanged: List<Salvo> get() = salvos.drop(exchange.firstSalvo)

/** The dice [side] has rolled in this very round, while they can still change. */
internal fun Fight.lying(side: Side): Salvo? = changeable(side)?.takeIf { it.round == round }

internal fun List<Squad>.after(reply: Reply): List<Squad> = when (reply) {
    is Reply.Took -> map { it.after(reply.losses) }
    is Reply.Played -> after(reply.play, reply.arrival)
    is Reply.Followed -> after(reply.effect, reply.ships)
}

internal fun Fight.answers(side: Side): List<Reply.Took> =
    exchange.replies.filterIsInstance<Reply.Took>().filter { it.side == side }

/** The ships of [side] that have sustained one of the hits of this round that came together. None does so twice. */
internal fun Fight.sustained(side: Side): Set<Int> =
    answers(side).filter { it.round >= fought }.flatMap { it.losses.sustained }.toSet()

/** The ships of [side] that have sustained in this round, whatever hit it was. */
internal fun Fight.sustainedInRound(side: Side): Set<Int> =
    sustained(side) + exchange.sustained[side].orEmpty().takeIf { exchange.round == fought }.orEmpty()

/** Whether a ship of the enemy keeps [side] from sustaining: also in the round that it is lost in, but no longer. */
internal fun Fight.cannotSustain(side: Side): Boolean {
    fun forbids(squad: Squad) = powers(side.enemy).of(squad.card).any { it.forbidsSustain }
    if (isBeforeLanding) return false
    val now = squads(side.enemy).filter(::forbids)
    if (exchange.round != fought) return now.any { it.standing > 0 }
    val began = began(side.enemy).filter(::forbids)
    val gone = began.flatMap { it.ships }.filterNot { it.stands }.map { it.id }.toSet()
    return (began + now).any { squad -> squad.ships.any { it.id !in gone } }
}

/** The ships of [side] that can sustain a hit now, the best first. */
fun Fight.sustainable(side: Side): List<Ship> {
    if (cannotSustain(side)) return emptyList()
    val spent = sustained(side)
    return squads(side).filter { it.card.abilities.sustainDamage }.flatMap { it.ships }
        .filter { it.state == ShipState.Whole && it.id !in spent }
}

/** The most hits [side] can take now. */
fun Fight.room(side: Side): Int = squads(side).sumOf { it.standing } + sustainable(side).size * perSustain(side)

internal fun Fight.with(reply: Reply): Fight = copy(exchange = exchange.copy(replies = exchange.replies + reply))

/** With other [replies]: the ships follow from them. */
internal fun Fight.replying(replies: List<Reply>): Fight {
    val changed = exchange.copy(replies = replies)
    return copy(
        exchange = changed,
        attacker = changed.unitsAfter(Side.Attacker),
        defender = changed.unitsAfter(Side.Defender),
    )
}

/** Without what followed the hits: they are open again. */
internal fun Fight.unsettled(out: HandedOut): Fight =
    replying(exchange.replies.filterIndexed { place, reply -> place < out.replies || reply !is Reply.Followed })

/** Direct Hit on [ship]: it is lost, the hit it sustained stays so, and what else its owner answered is open again. */
internal fun Fight.directlyHit(play: Play.DirectHit): Fight {
    val last = exchange.replies.indexOfLast { it is Reply.Took && it.side == play.on }
    val answer = exchange.replies[last] as Reply.Took
    val kept = answer.copy(losses = Losses(sustained = setOf(play.ship)), directHit = true)
    val before = exchange.replies.toMutableList().also { it[last] = kept }
    return replying(before + Reply.Played(play.on, play))
}

/** The squads after a [play] on their ships. Ships that come with it are numbered from [arrival]. */
internal fun List<Squad>.after(play: Play, arrival: Int): List<Squad> = when (play) {
    is Play.DirectHit -> map { it.after(Losses(destroyed = setOf(play.ship))) }

    is Play.Destroy -> map { it.after(Losses(destroyed = play.ships)) }

    is Play.Damage -> map { it.after(Losses(sustained = play.ships)) }

    is Play.Repair -> repaired(play.ships)

    is Play.Remove -> map { squad -> squad.copy(ships = squad.ships.filter { it.id !in play.ships }) }
        .filter { it.ships.isNotEmpty() }

    is Play.Add -> with(play.card, List(play.count) { Ship(arrival + it) })

    else -> this
}

internal fun List<Squad>.repaired(ids: Set<Int>): List<Squad> = map { squad ->
    squad.copy(
        ships = squad.ships.map {
            if (it.id in ids && it.state == ShipState.Damaged) it.copy(state = ShipState.Whole) else it
        },
    )
}

private fun List<Squad>.with(card: UnitProfile, ships: List<Ship>): List<Squad> = if (any { it.card == card }) {
    map { if (it.card == card) it.copy(ships = it.ships + ships) else it }
} else {
    (this + Squad(card, ships)).sortedWith(heaviestFirst)
}

/** The order in which squads stand. */
internal val heaviestFirst: Comparator<Squad> = compareBy(lossOrder.reversed()) { it.card }
