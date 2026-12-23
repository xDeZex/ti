package orrery.combat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.RollType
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

    /** An [effect] worked on [ships] by itself or by choice. It is worked out anew when the hits before it change. */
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
) {
    /** The ships [side] began it with. */
    internal fun began(side: Side): List<Squad> = units(side).filter { it.card.isShip }

    internal fun units(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender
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
    /** The hits of a barrage on each side that has any. */
    val barrage: Map<Side, Int> = emptyMap(),
)

internal val Fight.exchanged: List<Salvo> get() = salvos.drop(exchange.firstSalvo)

/** The dice [side] has rolled in this very round, while they can still change. */
internal fun Fight.lying(side: Side): Salvo? = changeable(side)?.takeIf { it.round == round }

/** The [replies] on [side] played again from the start. */
internal fun Exchange.shipsNow(side: Side): List<Squad> =
    replies.filter { it.side == side }.fold(units(side)) { squads, reply ->
        when (reply) {
            is Reply.Took -> squads.map { it.after(reply.losses) }
            is Reply.Played -> squads.after(reply.play, reply.arrival)
            is Reply.Followed -> squads.after(reply.effect, reply.ships)
        }
    }

/** All hits on a side. [barrage] ones find only fighters, and nobody takes them: they settle by themselves. */
internal data class Struck(val barrage: Int, val hits: Hits)

/** All hits on [side], taken ones too: what the dice give, with what was added and cancelled since. */
private fun Fight.struck(side: Side): Struck {
    val (barrage, combat) = exchanged.filter { it.side == side.enemy }
        .partition { it.roll == RollType.AntiFighterBarrage }
    val (heavyDice, freeDice) = combat.flatMap { it.dice }.partition { it.nonFighterFirst }
    val rolled = Hits(free = freeDice.sumOf { it.worth }, heavy = heavyDice.sumOf { it.worth })
    return exchange.replies.filterIsInstance<Reply.Played>().filter { it.side == side }
        .fold(Struck(barrage.sumOf { it.hits }, rolled)) { all, reply -> all.after(reply.play) }
}

private fun Struck.after(play: Play): Struck = when (play) {
    is Play.AddHits -> {
        val heavy = if (play.nonFighterFirst) play.hits else 0
        copy(hits = Hits(free = hits.free + play.hits - heavy, heavy = hits.heavy + heavy))
    }

    is Play.CancelHits -> {
        // A barrage's first; then the ones that leave the owner less choice.
        val ofBarrage = minOf(barrage, play.hits)
        val heavy = minOf(hits.heavy, play.hits - ofBarrage)
        val free = play.hits - ofBarrage - heavy
        Struck(barrage - ofBarrage, Hits(free = maxOf(hits.free - free, 0), heavy = hits.heavy - heavy))
    }

    else -> this
}

/** The hits on [side] that its owner takes, those taken already included. */
internal fun Fight.hitsOn(side: Side): Hits = struck(side).hits

/** The hits of a barrage on [side]. */
internal fun Fight.barrageOn(side: Side): Int = struck(side).barrage

internal fun Fight.answers(side: Side): List<Reply.Took> =
    exchange.replies.filterIsInstance<Reply.Took>().filter { it.side == side }

private fun Fight.fighters(side: Side): Set<Int> = (exchange.began(side) + squads(side))
    .filter { it.card.type == UnitType.Fighter }.flatMap { it.ships }.map { it.id }.toSet()

/** What [side] has still to take, or null for nothing. */
private fun Fight.owed(side: Side): FightStep.TakeHits? {
    val answers = answers(side)
    val hits = hitsOn(side)
    val fighters = fighters(side)
    val gone = answers.sumOf { absorbed(side, it.losses) + it.wasted }
    val byShips = answers.map { it.losses }
        .sumOf { absorbed(side, Losses(it.sustained - fighters, it.destroyed - fighters)) }
    val left = minOf(hits.total - gone, room(side))
    if (left <= 0) return null
    val heavy = if (hasNonFighter(side)) maxOf(hits.heavy - byShips, 0) else 0
    return FightStep.TakeHits(side, left, nonFighter = minOf(heavy, left))
}

internal fun Fight.owed(): List<FightStep.TakeHits> = Side.entries.mapNotNull(::owed)

private fun Fight.hasNonFighter(side: Side) = squads(side).any { it.card.type != UnitType.Fighter && it.standing > 0 }

/** The ships of [side] that sustained a hit of this exchange. None does so twice, though it be repaired. */
internal fun Fight.sustained(side: Side): Set<Int> = answers(side).flatMap { it.losses.sustained }.toSet()

/** The hits that one use of Sustain Damage cancels for [side]. */
private fun Fight.perSustain(side: Side): Int = powers(side).effect<CombatEffect.SustainCancels>()?.value?.fixed ?: 1

/** The hits that [side] takes with [losses]. The last ship to sustain may cancel more than there are. */
fun Fight.absorbed(side: Side, losses: Losses): Int = losses.sustained.size * perSustain(side) + losses.destroyed.size

/** Whether [losses] of [side] have a ship too many when they take [over] hits more than there are. */
private fun Fight.exceeds(side: Side, losses: Losses, over: Int) =
    (losses.destroyed.isNotEmpty() && over >= 1) || (losses.sustained.isNotEmpty() && over >= perSustain(side))

/** Whether [losses] give up more than the [FightStep.TakeHits] that is due asks for. */
fun Fight.isTooMuch(losses: Losses): Boolean {
    val due = step as? FightStep.TakeHits ?: return true
    return exceeds(due.side, losses, over = absorbed(due.side, losses) - due.hits)
}

/** Whether a ship of the enemy keeps [side] from sustaining: also in the round that it is lost in. */
internal fun Fight.cannotSustain(side: Side): Boolean = (exchange.began(side.enemy) + squads(side.enemy)).any { squad ->
    squad.standing > 0 && powers(side.enemy).of(squad.card).any { it.forbidsSustain }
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
        attacker = changed.shipsNow(Side.Attacker),
        defender = changed.shipsNow(Side.Defender),
    )
}

/** Takes back the last answers of a side that took more hits than there are now, for its owner to choose anew. */
internal fun Fight.withoutSurplus(): Fight = Side.entries.fold(this) { fight, side ->
    val taken = fight.answers(side).sumOf { fight.absorbed(side, it.losses) }
    val replies = fight.exchange.replies
    val last = replies.indexOfLast { it is Reply.Took && it.side == side && !it.directHit }
    val answer = replies.getOrNull(last) as? Reply.Took
    if (answer != null && fight.exceeds(side, answer.losses, over = taken - fight.hitsOn(side).total)) {
        fight.replying(replies.filterIndexed { place, _ -> place != last }).withoutSurplus()
    } else {
        fight
    }
}

/** Without what followed the hits: they are open again. */
internal fun Fight.unsettled(out: HandedOut): Fight =
    replying(exchange.replies.filterIndexed { place, reply -> place < out.replies || reply !is Reply.Followed })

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
