package orrery.combat

import kotlin.random.Random
import kotlinx.serialization.Serializable
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

private const val FACES = 10

/** Ships that join a battle are numbered from here, clear of those that began it. */
private const val ARRIVALS = 1000

/** A die that [ship] would roll now, and what it needs. */
data class DueDie(val card: UnitProfile, val ship: Int, val needs: Int)

/**
 * A space battle on the table, one step at a time. It is plain data, dice included, and changes only by [perform]: the
 * same commands on the same start give the same battle on every device. The dice come from [seed], which is part of
 * the state, so taking a step back never buys a better roll.
 */
@Serializable
data class Fight(
    val matchup: Matchup,
    val attacker: List<Squad>,
    val defender: List<Squad>,
    val seed: Long,
    val round: Int = 1,
    /** What is still to come of this round; the first is what is waited for. Empty only when the fight is over. */
    val steps: List<FightStep> = emptyList(),
    /** Who leaves when this round is over. */
    val retreating: Side? = null,
    val salvos: List<Salvo> = emptyList(),
    val ending: Ending? = null,
    /** The moments for a card since the last roll or loss. They close by themselves with the next one. */
    val open: List<CombatWindow> = emptyList(),
    /** Every card and ability played, in order. A bonus works from here. */
    val plays: List<FightCommand.Play> = emptyList(),
    /** What can still change, and how the ships and hits came to be as they are. */
    val exchange: Exchange = Exchange(attacker, defender),
    /** How many ships have joined since the start, gone ones included, so that no two ever share an id. */
    val joined: Int = 0,
    /** What the cards of each side do. */
    val powers: Map<Side, Powers> = emptyMap(),
) {
    val step: FightStep? get() = steps.firstOrNull()

    fun squads(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender

    /** What [side] has rolled in this round, or null while it has not. */
    fun salvo(side: Side): Salvo? = salvos.lastOrNull { it.round == round && it.side == side }

    fun powers(side: Side): Powers = powers[side] ?: Powers()

    /** The dice [side] would roll now, one entry for each: what it needs, by ship. */
    fun dice(side: Side): List<Pair<UnitProfile, Int>> = toRoll(side).map { it.card to it.needs }

    /** The dice [side] would roll now, ship by ship. */
    fun toRoll(side: Side): List<DueDie> {
        val extra = played<Play.ExtraDie>(side).filter { it.roll == RollType.Combat }.groupingBy { it.ship }.eachCount()
        return squads(side).flatMap { squad ->
            val shot = shot(side, squad.card) ?: return@flatMap emptyList()
            squad.ships.filter { it.state != ShipState.Lost }.flatMap { ship ->
                List(shot.dice + (extra[ship.id] ?: 0)) { die(side, shot, squad.card, ship.id) }
            }
        }
    }

    /** What the ships of a [card] roll in this round. */
    private fun shot(side: Side, card: UnitProfile): Shot? {
        val party = matchup.party(side)
        val standing = squads(side).filter { it.standing > 0 }
        return Gunnery(Battlefield.Space, powers(side), powers(side.enemy), party.bonus, party.reroll).combat(
            card,
            texts = standing.flatMap { powers(side).of(it.card) },
            firstRound = round == 1,
            targets = squads(side.enemy).filter { it.card.type != UnitType.Fighter }.sumOf { it.standing },
        )
    }

    /** One die of a [shot] by this [ship]. */
    private fun die(side: Side, shot: Shot, card: UnitProfile, ship: Int): DueDie {
        val bonus = played<Play.Bonus>(side).filter { it.covers(RollType.Combat, card, ship) }.sumOf { it.amount }
        return DueDie(card, ship, shot.needs - bonus)
    }

    /** The plays of a kind on [side] that work in this round. */
    private inline fun <reified P : Play> played(side: Side): List<P> = plays.filter { command ->
        val play = command.play
        command.round == round || (command.round < round && play is Play.Bonus && play.wholeBattle)
    }.mapNotNull { it.play as? P }.filter { it.on == side }

    /** Retreats are announced before the first roll of a round. */
    val canAnnounce: Boolean get() = ending == null && salvos.none { it.round == round }

    /** The state after [command]; the same state when it does not fit, such as one that comes too late. */
    fun perform(command: FightCommand): Fight = when {
        command.round != round -> this

        command is FightCommand.Play ->
            if (command.seen == plays.size && fits(command.play)) play(command) else this

        ending != null -> this

        else -> when (command) {
            is FightCommand.Announce -> when {
                command.leaves -> announce(command.side)
                retreating == command.side -> announce(null)
                else -> this
            }

            is FightCommand.Roll -> if (step == FightStep.Roll(command.side)) roll() else this

            is FightCommand.Take -> {
                val due = step as? FightStep.TakeHits
                if (due?.side == command.side && command.seen == plays.size) take(command.losses) else this
            }

            is FightCommand.Play -> this
        }
    }

    /** [side] will leave after this round; null takes it back. Changes nothing once the round has begun. */
    internal fun announce(side: Side?): Fight {
        // The defender goes first and bars the attacker.
        val barred = side == Side.Attacker && retreating == Side.Defender
        return if (canAnnounce && !barred) leaving(side) else this
    }

    /** [side] leaves after this round, also when the battle comes back to it later. */
    private fun leaving(side: Side?): Fight {
        val out = exchange.handedOut
        return copy(
            retreating = side,
            exchange = if (out?.round == round) exchange.copy(handedOut = out.copy(retreating = side)) else exchange,
        )
    }

    /** The [FightStep.Roll] that is due; changes nothing at another step. */
    internal fun roll(): Fight {
        val side = (step as? FightStep.Roll)?.side ?: return this
        // The other side's dice may lie there already, and are one exchange with these.
        val next = if (exchange.handedOut != null || exchanged.isEmpty()) {
            Exchange(attacker, defender, firstSalvo = salvos.size)
        } else {
            exchange
        }
        return throwing { face ->
            val reroll = matchup.party(side).reroll
            val rolled = toRoll(side).map { (card, ship, needs) ->
                val first = face()
                if (reroll && first < needs) {
                    RolledDie(card, face(), needs, rerolled = first, ship = ship)
                } else {
                    RolledDie(card, first, needs, ship = ship)
                }
            }
            copy(
                steps = steps.drop(1),
                salvos = salvos + Salvo(round, side, rolled),
                open = emptyList(),
                exchange = next,
            )
        }.proceed()
    }

    /** What [act] makes of new faces. The next throw has another seed. */
    private fun throwing(act: (face: () -> Int) -> Fight): Fight {
        val random = Random(seed)
        val after = act { random.nextInt(1, FACES + 1) }
        return after.copy(seed = random.nextLong())
    }

    /** The window that is due opens, and the battle goes on. */
    private fun openWindow(window: CombatWindow): Fight {
        val opened = copy(steps = steps.drop(1), open = open + window)
        return if (window == CombatWindow.AfterSpaceRoll) opened.handOut() else opened.proceed()
    }

    /** Hands the hits to their owners, the attacker's first, before the steps that are left. */
    private fun handOut(): Fight = copy(
        steps = owed() + steps,
        exchange = exchange.copy(handedOut = HandedOut(round, retreating, steps)),
    ).proceed()

    /** The answer that spares the most: the best ships sustain, then the loss order of the odds. Only ever offered. */
    fun suggestion(): Losses {
        val due = step as? FightStep.TakeHits ?: return Losses()
        val spent = sustained(due.side)
        val cheapestFirst = squads(due.side).sortedWith(compareBy(lossOrder) { it.card })
        val sustained = cheapestFirst.asReversed().filter { it.card.abilities.sustainDamage }
            .flatMap { it.ships.filter { ship -> ship.state == ShipState.Whole && ship.id !in spent } }
            .take(due.hits).map { it.id }.toSet()

        // Of one kind the damaged go first, those that sustain now included.
        fun lost(from: List<Squad>) = from.flatMap { squad ->
            squad.ships.filter { it.state != ShipState.Lost }
                .sortedBy { it.state == ShipState.Whole && it.id !in sustained }.map { it.id }
        }
        val restricted = lost(cheapestFirst.filter { it.card.type != UnitType.Fighter })
            .take(maxOf(due.nonFighter - sustained.size, 0))
        val destroyed = (restricted + lost(cheapestFirst)).distinct().take(due.hits - sustained.size).toSet()
        return Losses(sustained, destroyed)
    }

    /** Whether [losses] is a full answer to the [FightStep.TakeHits] that is due. Nobody has to sustain. */
    fun accepts(losses: Losses): Boolean {
        val due = step as? FightStep.TakeHits ?: return false
        val able = damageable(due.side).map { it.id }.toSet()
        // Hits are left over when every ship is lost without sustaining all it could.
        val all = losses.hits == due.hits || (losses.hits < due.hits && takesAll(due.side, losses))
        return all && standing(due.side).map { it.id }.containsAll(losses.destroyed) &&
            able.containsAll(losses.sustained)
    }

    private fun takesAll(side: Side, losses: Losses) = losses.destroyed == standing(side).map { it.id }.toSet()

    /** Changes nothing unless it [accepts] them. */
    internal fun take(losses: Losses): Fight {
        if (!accepts(losses)) return this
        val side = (step as FightStep.TakeHits).side
        val before = answers(side).sumOf { it.losses.hits + it.wasted }
        val wasted = if (takesAll(side, losses)) maxOf(hitsOn(side).total - before - losses.hits, 0) else 0
        val after = squads(side).map { it.after(losses) }
        val answers = listOfNotNull(
            CombatWindow.AfterSustain.takeIf { losses.sustained.isNotEmpty() },
            CombatWindow.AfterShipDestroyed.takeIf { losses.destroyed.isNotEmpty() },
        )
        return with(side, after).with(Reply.Took(side, losses, wasted))
            .copy(steps = answers.map(FightStep::Window) + steps.drop(1), open = emptyList()).proceed()
    }

    private fun with(side: Side, squads: List<Squad>) =
        if (side == Side.Attacker) copy(attacker = squads) else copy(defender = squads)

    /** A [command] that fits: what it does, and then what follows from it for the battle. */
    private fun play(command: FightCommand.Play): Fight {
        val play = command.play
        val lying = lying(play.on)
        val done = when (play) {
            is Play.Bonus -> if (lying == null || lying.roll !in play.rolls) {
                this
            } else {
                changing(play.on) { _, die ->
                    val ship = die.ship
                    if (ship != null && play.covers(lying.roll, die.card, ship)) {
                        die.copy(needs = die.needs - play.amount)
                    } else {
                        die
                    }
                }
            }

            is Play.Reroll -> throwing { face ->
                changing(play.on) { place, die ->
                    if (place in play.dice) die.copy(face = face(), rerolled = die.face, plus = 0) else die
                }
            }

            is Play.ChangeDie -> changing(play.on) { place, die ->
                if (place == play.die) die.copy(plus = die.plus + play.amount) else die
            }

            is Play.ExtraDie -> if (lying == null || lying.roll != play.roll) this else throwOneMore(play, lying)

            is Play.AddHits, is Play.CancelHits -> with(Reply.Played(play.on, play))

            is Play.DirectHit -> directlyHit(play)

            is Play.Destroy, is Play.Damage, is Play.Repair, is Play.Remove, is Play.Add -> {
                val arrival = ARRIVALS + joined
                with(play.on, squads(play.on).after(play, arrival)).with(Reply.Played(play.on, play, arrival))
                    .copy(joined = joined + ((play as? Play.Add)?.count ?: 0))
            }

            is Play.Retreat -> leaving(play.on.takeIf { play.leaves })

            is Play.Draw -> copy(ending = Ending.Draw, steps = emptyList(), open = emptyList())
        }
        return done.copy(plays = plays + command).run { if (canPlay) resettled() else this }
    }

    /** With other dice in the salvo of [side] that can still change. */
    private fun changing(side: Side, change: (Int, RolledDie) -> RolledDie): Fight {
        val salvo = changeable(side) ?: return this
        return replacing(salvo, salvo.copy(dice = salvo.dice.mapIndexed(change)))
    }

    private fun replacing(old: Salvo, new: Salvo) = copy(salvos = salvos.map { if (it === old) new else it })

    private fun throwOneMore(play: Play.ExtraDie, lying: Salvo): Fight {
        val card = exchange.began(play.on).first { squad -> squad.ships.any { it.id == play.ship } }.card
        return throwing { face ->
            val due = die(play.on, checkNotNull(shot(play.on, card)), card, play.ship)
            val die = RolledDie(card, face(), due.needs, ship = play.ship)
            replacing(lying, lying.copy(dice = lying.dice + die))
        }
    }

    /**
     * Follows up a play. Where it changes what is owed, or who has won, the battle goes back to where the hits were
     * handed out and on from there; otherwise it stays where it is.
     */
    private fun resettled(): Fight {
        val out = exchange.handedOut
        if (out == null) {
            // One side has rolled, or nobody yet.
            val now = if (ending == null) this else resumed()
            val dueAtOnce = exchanged.isEmpty() && now.ending == null && now.owed().isNotEmpty()
            return if (dueAtOnce) now.handOut() else now.proceed()
        }
        val fair = withoutSurplus()
        val due = fair.owed()
        val pending = steps.filterIsInstance<FightStep.TakeHits>()
        val stays = ending == null && due == pending && (due.isNotEmpty() || !someoneIsGone)
        return if (stays) {
            fair
        } else {
            fair.copy(
                round = out.round,
                retreating = out.retreating,
                ending = null,
                steps = due + out.rest,
                open = if (due.isEmpty() || exchanged.isEmpty()) emptyList() else listOf(CombatWindow.AfterSpaceRoll),
            ).proceed()
        }
    }

    /** A battle that ended before hits were handed out goes on with what was left of its round. */
    private fun resumed(): Fight {
        val going = copy(ending = null)
        val last = salvo(Side.Defender) ?: salvo(Side.Attacker) ?: return going.begin()
        return going.copy(steps = roundSteps().dropWhile { it != FightStep.Roll(last.side) }.drop(1))
    }

    private val someoneIsGone get() = Side.entries.any { side -> squads(side).none { it.standing > 0 } }

    /** Goes on to the next step that is waited for, and ends the round once none is left of it. */
    private fun proceed(): Fight = when (val next = step) {
        is FightStep.Window -> openWindow(next.window)
        is FightStep.Roll -> if (someoneIsGone) concluded() else this
        is FightStep.TakeHits -> this
        null -> if (ending != null) this else concluded()
    }

    /** What the battle comes to when a round is over, or a side is gone before that. */
    private fun concluded(): Fight {
        val standing = Side.entries.filter { side -> squads(side).any { it.standing > 0 } }
        val leaver = retreating
        val ending = when {
            standing.isEmpty() -> Ending.BothGone
            standing.size == 1 -> Ending.Won(standing.single())
            leaver != null -> Ending.Retreated(leaver)
            else -> return copy(round = round + 1, retreating = null).begin()
        }
        return copy(ending = ending, steps = emptyList())
    }

    /** Queues the steps of a round, unless no die could ever hit. */
    internal fun begin(): Fight {
        val harmless = Side.entries.all { side -> dice(side).none { (_, needs) -> needs <= FACES } }
        return when {
            someoneIsGone -> concluded()
            harmless -> copy(ending = Ending.Stalemate, steps = emptyList())
            else -> copy(steps = roundSteps()).proceed()
        }
    }

    private fun roundSteps(): List<FightStep> = listOf(
        FightStep.Window(if (round == 1) CombatWindow.StartOfSpaceCombat else CombatWindow.StartOfSpaceRound),
        FightStep.Window(CombatWindow.AnnounceRetreats),
        FightStep.Window(CombatWindow.BeforeSpaceRoll),
        FightStep.Roll(Side.Attacker),
        FightStep.Roll(Side.Defender),
        FightStep.Window(CombatWindow.AfterSpaceRoll),
        FightStep.Window(CombatWindow.EndOfSpaceRound),
    )
}

private fun Play.Bonus.covers(roll: RollType, card: UnitProfile, ship: Int): Boolean = roll in rolls &&
    when (val to = ships) {
        Rollers.All -> true
        is Rollers.OfType -> card.type == to.unit
        is Rollers.One -> ship == to.ship
    }
