package orrery.combat

import kotlinx.serialization.Serializable
import orrery.catalog.CombatEffect
import orrery.catalog.CombatWindow
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.catalog.UnitType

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
    /** Whether any face hits. */
    internal val canHit: Boolean get() = needs <= FACES || (critical != null && critical.natural <= FACES)

    internal fun rolled(face: Int, number: Int) = RolledDie(
        card,
        face,
        needs,
        ship = ship,
        critical = critical,
        nonFighterFirst = nonFighterFirst,
        number = number,
    )
}

/**
 * A battle on the table, in space or for one planet, one step at a time. It is plain data, dice included, and changes only by [perform]: the
 * same commands on the same start give the same battle on every device. What each die shows follows from the [seed] and
 * which die it is, so taking a step back never buys a better roll, whatever else is done then.
 */
@Serializable
data class Fight(
    val matchup: Matchup,
    /** The ships of a side, and the ground forces they carry; on the ground the forces that fight there. */
    val attacker: List<Squad>,
    val defender: List<Squad>,
    val seed: Long,
    val round: Int = 1,
    /** What is still to come of this round; the first is what is waited for. Empty only when the fight is over. */
    val steps: List<FightStep> = emptyList(),
    /** Who leaves when this round is over. */
    val retreating: Side? = null,
    /** Who leaves after the next round: it was said there before the battle went back to this one. */
    val leavesNext: Side? = null,
    val salvos: List<Salvo> = emptyList(),
    val ending: Ending? = null,
    /** The moments for a card since the last roll or loss. They close by themselves with the next one. */
    val open: List<CombatWindow> = emptyList(),
    /** Every card and ability played, in order. A bonus works from here. */
    val plays: List<PlayedCard> = emptyList(),
    /** What can still change, and how the ships and hits came to be as they are. */
    val exchange: Exchange = Exchange(attacker, defender),
    /** How many ships have joined since the start, gone ones included, so that no two ever share an id. */
    val joined: Int = 0,
    /** What the cards of each side do. */
    val powers: Map<Side, Powers> = emptyMap(),
    /**
     * What helps a side from beside the fight: a PDS in range of the ships, and on the ground the structures of the
     * planet and the ships above it. Nothing hits it here.
     */
    val guns: Map<Side, List<Squad>> = emptyMap(),
    /** Own space docks in the system. */
    val docks: Map<Side, UnitProfile> = emptyMap(),
    /**
     * How many commands have done something. A [FightCommand] is for one moment only. The number says which state it is
     * only while nobody goes back: after a step back or a restart the same numbers come round again, for other states.
     * So whoever shares a battle between devices must also tell which line of it a command belongs to.
     */
    val moment: Int = 0,
    /** Where it stood when it ended, should a play open it again. */
    val left: Left? = null,
    /** The rolls and what was to follow them, when one is passed over since a side has no ship left. */
    val passedOver: List<FightStep> = emptyList(),
    /** The sides whose floating space dock was still there when it ended; null before that. */
    val afloat: Set<Side>? = null,
    /** What was chosen when it ended. It is not asked again when a play that comes after leaves the question the same. */
    val settled: List<Settled> = emptyList(),
) {
    val step: FightStep? get() = steps.firstOrNull()

    val field: Battlefield get() = matchup.field

    /** The units of [side] that fight: ships in space, ground forces on a planet. */
    fun squads(side: Side): List<Squad> = units(side).filter { field.fights(it.card) }

    /** The ground forces that the ships of [side] carry. */
    fun cargo(side: Side): List<Squad> = units(side).filterNot { field.fights(it.card) }

    internal fun units(side: Side): List<Squad> = if (side == Side.Attacker) attacker else defender

    /** Whether the first round has come. Before it only bombardment and space cannon; without it there was no combat. */
    val hasBegun: Boolean get() = FightStep.Window(this.field.startOfCombat) !in steps

    /** The round that units sustain in: 0 before the first. */
    internal val fought: Int get() = if (hasBegun) round else 0

    /** What [side] has rolled in this round, or null while it has not. */
    fun salvo(side: Side, roll: RollType = RollType.Combat): Salvo? =
        salvos.lastOrNull { it.round == round && it.side == side && it.roll == roll }

    /** The kind of roll that is due, or else the one a round is about. */
    private val rolling: RollType get() = (step as? FightStep.Roll)?.roll ?: RollType.Combat

    fun powers(side: Side): Powers = powers[side] ?: Powers()

    /** The dice [side] would roll now, one entry for each: what it needs, by ship. */
    fun dice(side: Side): List<Pair<UnitProfile, Int>> = toRoll(side, rolling).map { it.card to it.needs }

    /** The dice [side] would roll now for [roll], unit by unit. */
    fun toRoll(side: Side, roll: RollType = RollType.Combat): List<DueDie> {
        if (roll == RollType.Ambush) return ambushers(side)
        if (isPrevented(side, roll)) return emptyList()
        val extra = played<Play.ExtraDie>(side).filter { it.roll == roll }.groupingBy { it.ship }.eachCount()
        val each = shooters(side, roll).flatMap { squad ->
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
        return Gunnery(field, powers(side), powers(side.enemy), party.bonus, party.reroll)
    }

    /** The ships of [side] when a salvo was rolled, which its dice go by. */
    private fun whenRolled(salvo: Salvo, side: Side) =
        exchange.unitsAfter(side, salvo.after).filter { field.fights(it.card) }

    internal fun shipsWhenRolled(salvo: Salvo): List<Squad> = whenRolled(salvo, salvo.side)

    /** What the ships of a [card] roll in this round, beside [own] ones and against [enemy] ones. */
    private fun shot(
        side: Side,
        card: UnitProfile,
        roll: RollType,
        own: List<Squad> = squads(side),
        enemy: List<Squad> = squads(side.enemy),
    ): Shot? {
        if (roll != RollType.Combat) return gunnery(side).ability(card, roll)
        return gunnery(side).combat(
            card,
            texts = (own + guns[side].orEmpty()).filter { it.standing > 0 }.flatMap { powers(side).of(it.card) },
            firstRound = round == 1,
            targets = enemy.filter { it.card.type != UnitType.Fighter }.sumOf { it.standing },
        )
    }

    /** One die of a [shot] by this [ship]. */
    private fun die(side: Side, shot: Shot, card: UnitProfile, ship: Int, roll: RollType): DueDie {
        val bonus = played<Play.Bonus>(side).filter { it.covers(roll, card, ship) }.sumOf { it.amount }
        return DueDie(card, ship, shot.needs - bonus, shot.critical, shot.heavy)
    }

    /** The plays of a kind on [side] that work in this round. */
    private inline fun <reified P : Play> played(side: Side): List<P> = plays.filter { (round, _, play) ->
        round == this.round || (round < this.round && play is Play.Bonus && play.wholeBattle)
    }.mapNotNull { it.play as? P }.filter { it.on == side }

    /** Whether the combat rolls of a round are next, and nobody has made any of them. */
    val isBeforeRolls: Boolean get() = ending == null && step !is FightStep.Choose &&
        (steps.firstOrNull { it is FightStep.Roll } as? FightStep.Roll)?.roll == RollType.Combat &&
        salvos.none { it.round == round && it.roll == RollType.Combat }

    /** Retreats are announced before the combat rolls of a round, and after a barrage. */
    val canAnnounce: Boolean get() = this.field == Battlefield.Space && isBeforeRolls

    /** The state after [command]; the same state when it does not fit, such as one that comes too late. */
    fun perform(command: FightCommand): Fight {
        val after = if (command.moment == moment) done(command) else this
        return if (after == this) this else after.copy(moment = moment + 1)
    }

    private fun done(command: FightCommand): Fight = when (command) {
        is FightCommand.Announce -> when {
            command.leaves -> announce(command.side)
            retreating == command.side -> announce(null)
            else -> this
        }

        is FightCommand.Roll -> if (step == FightStep.Roll(command.side, command.roll)) roll() else this

        is FightCommand.Take ->
            if ((step as? FightStep.TakeHits)?.side == command.side) take(command.losses) else this

        is FightCommand.Choose -> {
            val due = step as? FightStep.Choose
            val fits = due?.side == command.side && due.effect == command.effect && acceptsChoice(command.ships)
            if (fits) choose(command.ships).proceed() else this
        }

        is FightCommand.Play -> if (fits(command.play)) play(command) else this

        is FightCommand.Name -> copy(
            plays = plays.mapIndexed { place, play ->
                if (place == command.play) play.copy(card = command.card) else play
            },
        )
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
            val spent = Side.entries.associateWith(::sustainedInRound).filterValues { it.isNotEmpty() }
            Exchange(attacker, defender, firstSalvo = salvos.size, round = fought, sustained = spent)
        } else {
            exchange
        }
        val reroll = gunnery(side).rerolls(roll, firstRound = round == 1)
        val due = toRoll(side, roll)
        val times = gunnery(side).multiplier(roll)
        val salvo = Salvo(round, side, dice = emptyList(), roll, after = next.replies.size, times = times)
        val thrownIn = next.roundOf(salvo)
        val dice = due.mapIndexed { place, die ->
            val number = due.take(place).count { it.ship == die.ship }
            val first = die.rolled(face(seed, Throw(thrownIn, side, roll, die.ship, number)), number)
            if (reroll && first.worth == 0) first.rolledAgain(salvo, thrownIn) else first
        }
        return copy(
            steps = steps.drop(1),
            salvos = salvos + salvo.copy(dice = dice),
            open = emptyList(),
            exchange = next,
        ).proceed()
    }

    private fun RolledDie.rolledAgain(of: Salvo, thrownIn: Int = exchange.roundOf(of)): RolledDie {
        val thrown = Throw(thrownIn, of.side, of.roll, checkNotNull(ship), number, again + 1)
        return copy(face = face(seed, thrown), rerolled = face, plus = 0, again = again + 1)
    }

    /** The window that is due opens, and the battle goes on. */
    private fun openWindow(window: CombatWindow): Fight {
        val passed = copy(steps = steps.drop(1))
        val opened = passed.copy(open = (open + window).distinct())
        val barrage = salvos.any { it.round == round && it.roll == RollType.AntiFighterBarrage }
        return when (window) {
            CombatWindow.AfterUnitAbilityRoll -> opened.cannonHandedOut() ?: passed.proceed()

            field.startOfCombat, field.startOfRound -> when {
                isAmbushed -> copy(open = listOf(window)).handOut()
                someoneIsGone -> concluded()
                isHarmless -> over(Ending.Stalemate)
                else -> opened.proceed()
            }

            field.afterRoll -> opened.handOut()

            CombatWindow.AntiFighterBarrage -> if (barrage) opened.handOut() else passed.proceed()

            CombatWindow.AnnounceRetreats -> if (someoneIsGone) concluded() else opened.proceed()

            else -> opened.proceed()
        }
    }

    /** Hands out what cannon or a bombardment have just hit, or null when neither did. What has no room goes at once. */
    private fun cannonHandedOut(): Fight? {
        val target = shotAt?.takeIf { exchange.handedOut == null } ?: return null
        val cancelled = cancelledByCard(target)?.let { with(it) } ?: this
        return cancelled.copy(steps = checksOfRoom(listOf(target)) + steps).handOut()
    }

    /** Hands the hits to their owners, the attacker's first, before the steps that are left. */
    private fun handOut(): Fight {
        val due = owed()
        val rest = checksOfRoom(due.map { it.side }) + steps
        return copy(
            steps = due + rest,
            exchange = exchange.copy(handedOut = HandedOut(round, retreating, rest, exchange.replies.size)),
        ).proceed()
    }

    /** After hits on these [sides] before the combat what has no room goes at once, whoever made them. */
    private fun checksOfRoom(sides: List<Side>): List<FightStep> = if (hasBegun ||
        field != Battlefield.Space
    ) {
        emptyList()
    } else {
        sides.map { FightStep.Settle(it, Aftermath.Capacity) }.filterNot {
            it in
                steps
        }
    }

    /** Neither side can ever hit as things are. */
    private val isHarmless: Boolean get() = Side.entries.all { side -> toRoll(side).none { it.canHit } } &&
        steps.none { due ->
            when (due) {
                is FightStep.Roll -> due.roll != RollType.Combat && toRoll(due.side, due.roll).isNotEmpty()
                is FightStep.Settle -> due.effect == Aftermath.Assault && isAssaulted(due.on)
                else -> false
            }
        }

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
        val after = units(side).map { it.after(losses) }
        val answers = listOfNotNull(
            CombatWindow.AfterSustain.takeIf { losses.sustained.isNotEmpty() },
            field.afterLoss.takeIf { losses.destroyed.isNotEmpty() },
        )
        val taken = with(side, after).with(Reply.Took(side, losses, round = fought))
        // An answer against the rules may leave a hit that there was no room for.
        val rest = taken.owed() + steps.filterNot { it is FightStep.TakeHits }
        return taken.copy(steps = answers.map(FightStep::Window) + rest, open = emptyList()).proceed()
    }

    private fun with(side: Side, squads: List<Squad>) =
        if (side == Side.Attacker) copy(attacker = squads) else copy(defender = squads)

    /** A [command] that fits: what it does, and then what follows from it for the battle. */
    private fun play(command: FightCommand.Play): Fight {
        // Dice that no ship rolls change nothing by themselves.
        if (command.play is Play.FreeRoll) return noted(command)
        val before = reopened()
        val done = before.done(command.play)
        val told = done.noted(command)
        val after = if (done.canPlay) told.resettled(before, command.play) else told
        return if (after.ending == null) after.copy(settled = emptyList()) else after
    }

    private fun noted(command: FightCommand.Play): Fight =
        copy(plays = plays + PlayedCard(round, command.side, command.play, command.card))

    /** A battle that has ended stands where it did just before. */
    private fun reopened(): Fight = if (left == null) {
        this
    } else {
        replying(exchange.replies.take(left.replies))
            .copy(ending = null, steps = left.steps, left = null, afloat = null)
    }

    private fun done(play: Play): Fight = when (play) {
        is Play.Bonus -> lying(play.on)?.takeIf { it.roll in play.rolls }?.let { lying ->
            changing(lying) { _, die ->
                val ship = die.ship
                val counts = ship != null && play.covers(lying.roll, die.card, ship)
                if (counts) die.copy(needs = die.needs - play.amount) else die
            }
        } ?: this

        is Play.Reroll -> checkNotNull(changeable(play.on)).let { salvo ->
            changing(salvo) { place, die -> if (place in play.dice) die.rolledAgain(salvo) else die }
        }

        is Play.ChangeDie -> changing(checkNotNull(changeable(play.on))) { place, die ->
            if (place == play.die) die.copy(plus = die.plus + play.amount) else die
        }

        is Play.ExtraDie -> lying(play.on)?.takeIf { it.roll == play.roll }?.let { oneMore(play, it) } ?: this

        is Play.AddHits -> with(Reply.Played(play.on, play))

        is Play.CancelHits -> with(Reply.Played(play.on, tally(play.on).answeredBy(play)))

        is Play.DirectHit -> directlyHit(play)

        is Play.Destroy, is Play.Damage, is Play.Repair, is Play.Remove, is Play.Add -> {
            val arrival = ARRIVALS + joined
            with(play.on, units(play.on).after(play, arrival)).with(Reply.Played(play.on, play, arrival))
                .copy(joined = joined + ((play as? Play.Add)?.count ?: 0))
        }

        is Play.Retreat -> leaving(play.on.takeIf { play.leaves })

        is Play.FreeRoll -> this

        is Play.HoldFire -> copy(steps = steps.drop(1), open = emptyList())

        is Play.Draw -> copy(open = emptyList()).over(Ending.Draw)
    }

    /** With other dice in a [salvo] that can still change. */
    private fun changing(salvo: Salvo, change: (Int, RolledDie) -> RolledDie): Fight {
        val changed = salvo.copy(dice = salvo.dice.mapIndexed(change))
        return copy(salvos = salvos.map { if (it === salvo) changed else it })
    }

    /** The ship rolls one more as it would have with the others, whatever has become of the ships since. */
    private fun oneMore(play: Play.ExtraDie, lying: Salvo): Fight {
        val own = whenRolled(lying, play.on)
        val card = shooters(play.on, play.roll, own).first { squad -> squad.ships.any { it.id == play.ship } }.card
        val shot = checkNotNull(shot(play.on, card, play.roll, own, whenRolled(lying, play.on.enemy)))
        val number = lying.dice.count { it.ship == play.ship }
        val thrown = Throw(exchange.roundOf(lying), play.on, play.roll, play.ship, number)
        val first = die(play.on, shot, card, play.ship, play.roll).rolled(face(seed, thrown), number)
        val reroll = gunnery(play.on).rerolls(play.roll, firstRound = round == 1)
        val more = if (reroll && first.worth == 0) first.rolledAgain(lying) else first
        return copy(salvos = salvos.map { if (it === lying) it.copy(dice = it.dice + more) else it })
    }

    /**
     * Follows up a [play] in what was the battle [before] it. Hits that it adds are owed where the battle stands. Where
     * it changes hits that something has already followed from, the battle goes back to where they were handed out.
     */
    private fun resettled(before: Fight, play: Play): Fight {
        if (passedOver.isNotEmpty() && !someoneIsGone) return resumed()
        val (fitted, reopens) = fitting()
        val fair = fitted.askingAnew()
        val out = fair.exchange.handedOut
        return when {
            out != null && (reopens || fair.isDisturbed(before, play, out)) -> fair.back(out)

            // One side has rolled, and the hits wait for the other; or nobody has yet, and they are due at once.
            out == null && (exchanged.isNotEmpty() || fair.owed().isEmpty()) -> fair.fromBarrage().proceed()

            out == null -> fair.fromBarrage().run { copy(steps = roundOpened() + steps) }.handOut()

            else -> fair.owing().fromBarrage().proceed()
        }
    }

    /** A play may have changed which ships there are to choose from, and whether an effect works at all. */
    private fun askingAnew(): Fight =
        copy(steps = steps.map { if (it is FightStep.Choose) FightStep.Settle(it.on, it.effect) else it })

    /** Whether hits have changed that something has already followed from. */
    private fun isDisturbed(before: Fight, play: Play, out: HandedOut): Boolean {
        val changed = Side.entries.any { rolledOn(it) != before.rolledOn(it) || barrageOn(it) != before.barrageOn(it) }
        val followed = round > out.round || exchange.replies.drop(out.replies).any { it is Reply.Followed }
        if (changed && followed) return true
        if (play !is Play.DirectHit) return false
        val answer = before.exchange.replies.indexOfLast { it is Reply.Took && it.side == play.on }
        val losses = (before.exchange.replies[answer] as Reply.Took).losses
        // The other losses of that answer are chosen anew. Without any, it matters where the ships were counted since.
        val counted = before.exchange.replies.drop(answer + 1).any { it is Reply.Followed && it.effect in countsShips }
        return counted || (losses != Losses(setOf(play.ship)) && before.isSettled(answer))
    }

    private fun rolledOn(side: Side): Hits {
        val (heavy, free) = exchanged.filter { it.side == side.enemy }.flatMap { it.dice }
            .partition { it.nonFighterFirst }
        return Hits(free = free.sumOf { it.worth }, heavy = heavy.sumOf { it.worth })
    }

    /** What is owed now, before all that is still to come. */
    private fun owing(): Fight {
        val due = owed()
        val rest = steps.filterNot { it is FightStep.TakeHits }
        val interrupts = due.isNotEmpty() && step !is FightStep.TakeHits
        val opened = if (interrupts) roundOpened() else emptyList()
        return copy(steps = due + checksOfRoom(due.map { it.side }) + opened + rest)
    }

    /** The windows at the start of a round that are open. After an answer they open again. */
    private fun roundOpened() = open.filter { it in roundStart }.map { FightStep.Window(it, again = true) }

    /** Back to where the hits were handed out, and on from there. What was said about the next round still holds. */
    private fun back(out: HandedOut): Fight {
        val back = copy(
            round = out.round,
            retreating = out.retreating,
            leavesNext = if (round > out.round) retreating else leavesNext,
            steps = out.rest,
        ).unsettled(out).fitting().fight
        val owed = back.owed()
        val window = when (exchanged.lastOrNull()?.roll) {
            RollType.AntiFighterBarrage -> CombatWindow.AntiFighterBarrage
            RollType.SpaceCannon, RollType.Bombardment -> CombatWindow.AfterUnitAbilityRoll
            RollType.Ambush -> CombatWindow.StartOfSpaceCombat
            RollType.Combat -> field.afterRoll.takeIf { owed.isNotEmpty() }
            null -> null
        }
        val hit = Side.entries.filter { side -> owed.any { it.side == side } || back.answers(side).isNotEmpty() }
        return back.copy(steps = owed + back.checksOfRoom(hit) + out.rest, open = listOfNotNull(window)).proceed()
    }

    /** A roll was passed over since a side had no ship left. It has one again, and rolls. */
    private fun resumed(): Fight {
        val out = exchange.handedOut
        val replies = exchange.replies.filterIndexed { place, reply ->
            // The hit that Direct Hit has answered stays so.
            out == null || place < out.replies || reply is Reply.Played || (reply as? Reply.Took)?.directHit == true
        }
        return replying(replies).run { copy(exchange = exchange.copy(handedOut = null)) }
            .copy(steps = passedOver, passedOver = emptyList(), open = emptyList()).proceed()
    }

    /** Until the first roll a ship may join that has a barrage. */
    internal val barrageCanCome: Boolean get() = this.field == Battlefield.Space && round == 1 &&
        salvos.all { it.roll in optionalRolls }

    /** Such a ship's side rolls the barrage first after all. */
    private fun fromBarrage(): Fight {
        val isAhead = steps.any { it is FightStep.Roll && it.roll != RollType.Combat }
        val rolls = Side.entries.any { toRoll(it, RollType.AntiFighterBarrage).isNotEmpty() }
        if (!barrageCanCome || isAhead || !rolls) return this
        val before = steps.filter {
            it is FightStep.TakeHits || (it is FightStep.Window && it.window == CombatWindow.StartOfSpaceCombat)
        }
        return copy(
            steps = before + barrageSteps() + combatSteps(),
            open = open - CombatWindow.AnnounceRetreats - CombatWindow.BeforeSpaceRoll,
        )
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
            next is FightStep.Settle && next.effect == Aftermath.SelfRepair && someoneIsGone -> concluded()
            next is FightStep.Settle -> settle(next).proceed()
            next is FightStep.Roll && next.roll in beforehand -> cannonDue(next)
            next is FightStep.Roll && someoneIsGone -> if (hasRolled) passingOver().proceed() else concluded()
            next is FightStep.Roll && isIdle(next) -> copy(steps = steps.drop(1)).proceed()
            next is FightStep.Roll -> this
            else -> if (ending != null) this else concluded()
        }
    }

    /** Cannon and bombardment wait, unless they are none or have no target. They fire also for a side without a unit. */
    private fun cannonDue(due: FightStep.Roll): Fight {
        val hasTarget = squads(due.side.enemy).any { it.standing > 0 }
        return if (isIdle(due) || !hasTarget) {
            copy(steps = steps.drop(1)).proceed()
        } else {
            copy(open = (open + field.beforeFire(due.roll)).distinct())
        }
    }

    /** Whether somebody has rolled for combat in this round, or for a barrage whose hits are not handed out yet. */
    private val hasRolled get() = salvos.any { it.round == round && it.roll == RollType.Combat } ||
        (exchanged.isNotEmpty() && exchange.handedOut == null)

    /** A side was wiped out between the rolls: nobody else rolls, but what was rolled counts. */
    private fun passingOver() = copy(steps = steps.drop(1), passedOver = passedOver.ifEmpty { steps })

    /** A side without a barrage or cannon is not asked to roll. */
    private fun isIdle(due: FightStep.Roll) = due.roll != RollType.Combat && toRoll(due.side, due.roll).isEmpty()

    /** What the battle comes to when a round is over, or a side is gone before that. */
    private fun concluded(): Fight {
        val standing = Side.entries.filter { side -> squads(side).any { it.standing > 0 } }
        val leaver = retreating
        val ending = when {
            !hasBegun -> Ending.NoCombat(standing.singleOrNull())

            standing.isEmpty() -> Ending.BothGone

            standing.size == 1 -> Ending.Won(standing.single())

            leaver != null -> Ending.Retreated(leaver)

            else -> return copy(
                round = round + 1,
                retreating = leavesNext,
                leavesNext = null,
                passedOver = emptyList(),
            ).begin()
        }
        return over(ending)
    }

    /** Only now do the fighters and ground forces of both sides need something to carry them. */
    private fun over(ending: Ending): Fight {
        // At a stalemate neither side can hit, but they still face each other.
        val checked = if (ending == Ending.Stalemate || field != Battlefield.Space) emptyList() else Side.entries
        return copy(
            ending = ending,
            afloat = docksAfloat(ending),
            left = Left(steps, exchange.replies.size),
            steps = checked.map { FightStep.Settle(it, Aftermath.Capacity) },
        ).proceed()
    }

    /** Queues the steps of a round. */
    internal fun begin(): Fight = copy(steps = roundSteps()).proceed()

    private fun roundSteps(): List<FightStep> {
        if (field == Battlefield.Ground) return groundSteps()
        val repairs = Side.entries.filter(::repairsItself).map { FightStep.Settle(it, Aftermath.SelfRepair) }
        return if (round == 1) {
            val start = FightStep.Window(CombatWindow.StartOfSpaceCombat)
            // Its owner may wait with a repair until the others have used what they have at the start of combat.
            cannonSteps() + start + openingSteps() + repairs + barrageSteps() + combatSteps()
        } else {
            repairs + FightStep.Window(CombatWindow.StartOfSpaceRound) + combatSteps()
        }
    }

    private fun repairsItself(side: Side) =
        powers(side).texts.values.any { text -> text.any { it is CombatEffect.Repair } }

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

    internal fun repairOf(side: Side) = FightStep.Settle(side, Aftermath.Repair)
        .takeIf { powers(side).effect<CombatEffect.Repair>() != null }
}

/** What was still to come when a battle ended, and how many replies its [Exchange] had by then. */
@Serializable
data class Left(val steps: List<FightStep>, val replies: Int)

/** What follows from how many ships there are, before the first round of combat. */
private val countsShips = setOf(Aftermath.Capacity, Aftermath.Assault)

private val roundStart = setOf(
    CombatWindow.StartOfGroundCombat,
    CombatWindow.StartOfGroundRound,
    CombatWindow.StartOfSpaceCombat,
    CombatWindow.StartOfSpaceRound,
    CombatWindow.AnnounceRetreats,
    CombatWindow.BeforeSpaceRoll,
)

private fun Play.Bonus.covers(roll: RollType, card: UnitProfile, ship: Int): Boolean = roll in rolls &&
    roll != RollType.Ambush &&
    when (val to = ships) {
        Rollers.All -> true
        is Rollers.OfType -> card.type == to.unit
        is Rollers.One -> ship == to.ship
    }
