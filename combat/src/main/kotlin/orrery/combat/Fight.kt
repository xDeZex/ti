package orrery.combat

import kotlin.random.Random
import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

private const val FACES = 10

/** Ships that join a battle are numbered from here, clear of those that began it. */
private const val ARRIVALS = 1000

/** A die that [ship] would roll now, and what it needs. */
data class DueDie(
    val card: UnitProfile,
    val ship: Int,
    val needs: Int,
    val critical: Critical? = null,
    /** Its hits go to non-fighter ships while there are any. */
    val nonFighterFirst: Boolean = false,
) {
    internal fun rolled(face: Int, before: Int? = null) =
        RolledDie(card, face, needs, before, ship, critical = critical, nonFighterFirst = nonFighterFirst)
}

/**
 * A space battle on the table, one step at a time. It is plain data, dice included, and changes only by [perform]: the
 * same commands on the same start give the same battle on every device. The dice come from [seed], which is part of
 * the state, so taking a step back never buys a better roll.
 */
@Serializable
data class Fight(
    val matchup: Matchup,
    /** The ships of a side, and the ground forces they carry. */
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
    /** Own space docks in the system. */
    val docks: Map<Side, UnitProfile> = emptyMap(),
) {
    val step: FightStep? get() = steps.firstOrNull()

    /** The ships of [side]. */
    fun squads(side: Side): List<Squad> = units(side).filter { it.card.isShip }

    /** The ground forces that the ships of [side] carry. */
    fun cargo(side: Side): List<Squad> = units(side).filterNot { it.card.isShip }

    internal fun units(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender

    /** What [side] has rolled in this round, or null while it has not. */
    fun salvo(side: Side, roll: RollType = RollType.Combat): Salvo? =
        salvos.lastOrNull { it.round == round && it.side == side && it.roll == roll }

    /** The kind of roll that is due, or else the one a round is about. */
    private val rolling: RollType get() = (step as? FightStep.Roll)?.roll ?: RollType.Combat

    fun powers(side: Side): Powers = powers[side] ?: Powers()

    /** The dice [side] would roll now, one entry for each: what it needs, by ship. */
    fun dice(side: Side): List<Pair<UnitProfile, Int>> = toRoll(side, rolling).map { it.card to it.needs }

    /** The dice [side] would roll now for [roll], ship by ship. */
    fun toRoll(side: Side, roll: RollType = RollType.Combat): List<DueDie> {
        val extra = played<Play.ExtraDie>(side).filter { it.roll == roll }.groupingBy { it.ship }.eachCount()
        val each = squads(side).flatMap { squad ->
            val shot = shot(side, squad.card, roll) ?: return@flatMap emptyList()
            squad.ships.filter { it.stands }.flatMap { ship ->
                List(shot.dice + (extra[ship.id] ?: 0)) { die(side, shot, squad.card, ship.id, roll) }
            }
        }
        val more = gunnery(side).extraDice(roll, firstRound = round == 1)
        // Of equals the cheapest has it, as in the odds.
        val best = each.asReversed().best { it.needs }?.takeIf { more > 0 } ?: return each
        val last = each.indexOfLast { it.ship == best.ship } + 1
        return each.take(last) + List(more) { best } + each.drop(last)
    }

    private fun gunnery(side: Side): Gunnery {
        val party = matchup.party(side)
        return Gunnery(Battlefield.Space, powers(side), powers(side.enemy), party.bonus, party.reroll)
    }

    /** What the ships of a [card] roll in this round. */
    private fun shot(side: Side, card: UnitProfile, roll: RollType): Shot? {
        if (roll != RollType.Combat) return gunnery(side).ability(card, roll)
        val standing = squads(side).filter { it.standing > 0 }
        return gunnery(side).combat(
            card,
            texts = standing.flatMap { powers(side).of(it.card) },
            firstRound = round == 1,
            targets = squads(side.enemy).filter { it.card.type != UnitType.Fighter }.sumOf { it.standing },
        )
    }

    /** One die of a [shot] by this [ship]. */
    private fun die(side: Side, shot: Shot, card: UnitProfile, ship: Int, roll: RollType): DueDie {
        val bonus = played<Play.Bonus>(side).filter { it.covers(roll, card, ship) }.sumOf { it.amount }
        return DueDie(card, ship, shot.needs - bonus, shot.critical, shot.heavy)
    }

    /** The plays of a kind on [side] that work in this round. */
    private inline fun <reified P : Play> played(side: Side): List<P> = plays.filter { command ->
        val play = command.play
        command.round == round || (command.round < round && play is Play.Bonus && play.wholeBattle)
    }.mapNotNull { it.play as? P }.filter { it.on == side }

    /** Retreats are announced before the combat rolls of a round, and after a barrage. */
    val canAnnounce: Boolean get() = ending == null && step !is FightStep.Choose &&
        steps.none { it is FightStep.Roll && it.roll != RollType.Combat } &&
        salvos.none { it.round == round && it.roll == RollType.Combat }

    /** The state after [command]; the same state when it does not fit, such as one that comes too late. */
    fun perform(command: FightCommand): Fight = when {
        command is FightCommand.Name ->
            copy(
                plays = plays.mapIndexed { at, play ->
                    if (at ==
                        command.play
                    ) {
                        play.copy(card = command.card)
                    } else {
                        play
                    }
                },
            )

        command.round != round -> this

        command is FightCommand.Play ->
            if (command.seen == plays.size && fits(command.play)) play(command) else this

        ending != null && step !is FightStep.Choose -> this

        else -> when (command) {
            is FightCommand.Announce -> when {
                command.leaves -> announce(command.side)
                retreating == command.side -> announce(null)
                else -> this
            }

            is FightCommand.Roll -> if (step == FightStep.Roll(command.side, command.roll)) roll() else this

            is FightCommand.Take -> {
                val due = step as? FightStep.TakeHits
                if (due?.side == command.side && command.seen == plays.size) take(command.losses) else this
            }

            is FightCommand.Choose -> {
                val due = step as? FightStep.Choose
                if (due?.side == command.side && command.seen == plays.size && acceptsChoice(command.ships)) {
                    choose(command.ships).proceed()
                } else {
                    this
                }
            }

            is FightCommand.Play, is FightCommand.Name -> this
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
        val (side, roll) = step as? FightStep.Roll ?: return this
        // The other side's dice may lie there already, and are one exchange with these.
        val next = if (exchange.handedOut != null || exchanged.isEmpty()) {
            Exchange(attacker, defender, firstSalvo = salvos.size)
        } else {
            exchange
        }
        return throwing { face ->
            val reroll = gunnery(side).rerolls(roll, firstRound = round == 1)
            val rolled = toRoll(side, roll).map { due ->
                val first = due.rolled(face())
                if (reroll && first.worth == 0) due.rolled(face(), before = first.face) else first
            }
            copy(
                steps = steps.drop(1),
                salvos = salvos + Salvo(round, side, rolled, roll),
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
        val passed = copy(steps = steps.drop(1))
        val opened = passed.copy(open = open + window)
        val barrage = salvos.any { it.round == round && it.roll == RollType.AntiFighterBarrage }
        return when (window) {
            CombatWindow.AfterSpaceRoll -> opened.handOut()
            CombatWindow.AntiFighterBarrage -> if (barrage) opened.handOut() else passed.proceed()
            CombatWindow.AnnounceRetreats -> if (someoneIsGone) concluded() else opened.proceed()
            else -> opened.proceed()
        }
    }

    /** Hands the hits to their owners, the attacker's first, before the steps that are left. */
    private fun handOut(): Fight = copy(
        steps = owed() + steps,
        exchange = exchange.copy(
            handedOut = HandedOut(round, retreating, steps, exchange.replies.size, barrageHits()),
        ),
    ).proceed()

    private fun barrageHits() = Side.entries.associateWith { barrageOn(it) }.filterValues { it > 0 }

    /** The answer that spares the most: the best ships sustain, then the loss order of the odds. Only ever offered. */
    fun suggestion(): Losses {
        val due = step as? FightStep.TakeHits ?: return Losses()
        val side = due.side
        val cheapestFirst = squads(side).sortedWith(compareBy(lossOrder) { it.card })
        val sustained = mutableSetOf<Int>()
        for (ship in sustainable(side)) {
            if (absorbed(side, Losses(sustained)) < due.hits) sustained += ship.id
        }
        val spared = absorbed(side, Losses(sustained))

        // Of one kind the damaged go first, those that sustain now included.
        fun lost(from: List<Squad>) = from.flatMap { squad ->
            squad.ships.filter { it.stands }
                .sortedBy { it.state == ShipState.Whole && it.id !in sustained }.map { it.id }
        }
        val restricted = lost(cheapestFirst.filter { it.card.type != UnitType.Fighter })
            .take(maxOf(due.nonFighter - spared, 0))
        val destroyed = (restricted + lost(cheapestFirst)).distinct().take(maxOf(due.hits - spared, 0)).toSet()
        return Losses(sustained, destroyed)
    }

    /** Whether [losses] is a full answer to the [FightStep.TakeHits] that is due. Nobody has to sustain. */
    fun accepts(losses: Losses): Boolean {
        val due = step as? FightStep.TakeHits ?: return false
        val able = damageable(due.side).map { it.id }.toSet()
        // Hits are left over when every ship is lost without sustaining all it could.
        val all = absorbed(due.side, losses) >= due.hits || takesAll(due.side, losses)
        return all && !isTooMuch(losses) && standing(due.side).map { it.id }.containsAll(losses.destroyed) &&
            able.containsAll(losses.sustained)
    }

    private fun takesAll(side: Side, losses: Losses) = losses.destroyed == standing(side).map { it.id }.toSet()

    /** Changes nothing unless it [accepts] them. */
    internal fun take(losses: Losses): Fight {
        if (!accepts(losses)) return this
        val side = (step as FightStep.TakeHits).side
        val before = answers(side).sumOf { absorbed(side, it.losses) + it.wasted }
        val left = hitsOn(side).total - before - absorbed(side, losses)
        val wasted = if (takesAll(side, losses)) maxOf(left, 0) else 0
        val after = units(side).map { it.after(losses) }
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
                with(play.on, units(play.on).after(play, arrival)).with(Reply.Played(play.on, play, arrival))
                    .copy(joined = joined + ((play as? Play.Add)?.count ?: 0))
            }

            is Play.Retreat -> leaving(play.on.takeIf { play.leaves })

            is Play.Draw -> copy(open = emptyList()).over(Ending.Draw)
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
            val due = die(play.on, checkNotNull(shot(play.on, card, play.roll)), card, play.ship, play.roll)
            replacing(lying, lying.copy(dice = lying.dice + due.rolled(face())))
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
            return if (dueAtOnce) now.handOut() else now.fromBarrage().proceed()
        }
        val fair = withoutSurplus()
        // An answer that was taken back may leave other ships to choose from.
        val sameShips = fair === this || out.rest.none { it is FightStep.Settle }
        val due = fair.owed()
        val pending = steps.filterIsInstance<FightStep.TakeHits>()
        val decided = fair.someoneIsGone || fair.explodes
        val sameHits = due == pending && out.barrage == barrageHits()
        val stays = ending == null && sameHits && sameShips && (due.isNotEmpty() || !decided)
        return if (stays) {
            fair.choosingAnew().fromBarrage().proceed()
        } else {
            val back = fair.unsettled(out)
            val owed = back.owed()
            back.copy(
                round = out.round,
                retreating = out.retreating,
                ending = null,
                steps = owed + out.rest,
                open = listOfNotNull(
                    when {
                        exchanged.lastOrNull()?.roll == RollType.AntiFighterBarrage -> CombatWindow.AntiFighterBarrage
                        owed.isEmpty() || exchanged.isEmpty() -> null
                        else -> CombatWindow.AfterSpaceRoll
                    },
                ),
            ).proceed()
        }
    }

    /** A play may have changed which ships there are to choose from. */
    private fun choosingAnew(): Fight = when (val due = step) {
        is FightStep.Choose -> copy(steps = listOf(FightStep.Settle(due.on, due.effect)) + steps.drop(1))
        else -> this
    }

    /** Until the first roll a ship may join that has a barrage: then its side rolls that first after all. */
    private fun fromBarrage(): Fight = if (round == 1 && salvos.isEmpty() && step is FightStep.Roll) {
        copy(
            steps = roundSteps().dropWhile { it !is FightStep.Roll },
            open = open - CombatWindow.AnnounceRetreats - CombatWindow.BeforeSpaceRoll,
        )
    } else {
        this
    }

    /** A battle that ended before hits were handed out goes on with what was left of its round. */
    private fun resumed(): Fight {
        val before = exchange.replies.filterNot { it is Reply.Followed && it.effect == Aftermath.Capacity }
        val going = replying(before).copy(ending = null)
        val last = salvos.lastOrNull { it.round == round } ?: return going.begin()
        return going.copy(steps = roundSteps().dropWhile { it != FightStep.Roll(last.side, last.roll) }.drop(1))
    }

    /** Both sides' losses come at once: what follows from them waits for the last answer. */
    private val hitsAreDue get() = steps.any { it is FightStep.TakeHits }

    private val someoneIsGone get() = Side.entries.any { side -> squads(side).none { it.standing > 0 } }

    /** Goes on to the next step that is waited for, and ends the round once none is left of it. */
    private fun proceed(): Fight {
        val next = step
        return when {
            next is FightStep.TakeHits || next is FightStep.Choose -> this
            ending == null && explodes && !hitsAreDue -> exploded().proceed()
            next is FightStep.Window -> openWindow(next.window)
            next is FightStep.Settle -> settle(next).proceed()
            next is FightStep.Roll && someoneIsGone -> concluded()
            next is FightStep.Roll && isIdle(next) -> copy(steps = steps.drop(1)).proceed()
            next is FightStep.Roll -> this
            else -> if (ending != null) this else concluded()
        }
    }

    /** A side without a barrage is not asked to roll one. */
    private fun isIdle(due: FightStep.Roll) = due.roll != RollType.Combat && toRoll(due.side, due.roll).isEmpty()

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
        return over(ending)
    }

    /** Only now do the fighters and ground forces of both sides need something to carry them. */
    private fun over(ending: Ending): Fight =
        copy(ending = ending, steps = Side.entries.map { FightStep.Settle(it, Aftermath.Capacity) }).proceed()

    /** Queues the steps of a round, unless no die could ever hit. */
    internal fun begin(): Fight {
        if (someoneIsGone) return concluded()
        val now = selfRepaired()
        val harmless = Side.entries.all { side ->
            now.toRoll(side).none { it.needs <= FACES } &&
                (round > 1 || now.toRoll(side, RollType.AntiFighterBarrage).isEmpty())
        }
        return if (harmless) {
            now.copy(ending = Ending.Stalemate, steps = emptyList())
        } else {
            now.copy(steps = roundSteps()).proceed()
        }
    }

    private fun roundSteps(): List<FightStep> = if (round == 1) {
        listOf(FightStep.Window(CombatWindow.StartOfSpaceCombat)) + barrageSteps() + combatSteps()
    } else {
        listOf(FightStep.Window(CombatWindow.StartOfSpaceRound)) + combatSteps()
    }

    private fun barrageSteps(): List<FightStep> = Side.entries.map { FightStep.Roll(it, RollType.AntiFighterBarrage) } +
        FightStep.Window(CombatWindow.AntiFighterBarrage) +
        listOf(Aftermath.Barrage, Aftermath.Raid).flatMap { effect ->
            Side.entries.map { FightStep.Settle(it, effect) }
        }

    private fun combatSteps(): List<FightStep> = listOfNotNull(
        FightStep.Window(CombatWindow.AnnounceRetreats),
        FightStep.Window(CombatWindow.BeforeSpaceRoll),
        FightStep.Roll(Side.Attacker),
        FightStep.Roll(Side.Defender),
        FightStep.Window(CombatWindow.AfterSpaceRoll),
        repairOf(Side.Attacker),
        repairOf(Side.Defender),
        FightStep.Window(CombatWindow.EndOfSpaceRound),
    )

    private fun repairOf(side: Side) = FightStep.Settle(side, Aftermath.Repair)
        .takeIf { powers(side).effect<CombatEffect.Repair>() != null }
}

private fun Play.Bonus.covers(roll: RollType, card: UnitProfile, ship: Int): Boolean = roll in rolls &&
    when (val to = ships) {
        Rollers.All -> true
        is Rollers.OfType -> card.type == to.unit
        is Rollers.One -> ship == to.ship
    }
