package orrery.game.score

import orrery.catalog.GalacticEvent
import orrery.catalog.GameEnd
import orrery.catalog.Objective
import orrery.catalog.ObjectiveId
import orrery.catalog.PlanetKind
import orrery.catalog.VpSourceEntry
import orrery.catalog.VpValue
import orrery.catalog.extraPublicStage
import orrery.catalog.publicisesElectedSecret
import orrery.game.GrantId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.event.GameEvent
import orrery.game.event.GameReopened
import orrery.game.event.VpGranted
import orrery.game.log.GameState
import orrery.game.log.after
import orrery.game.round.Phase
import orrery.game.round.initiativeOrder
import orrery.game.round.speaker
import orrery.game.round.stepsToDo
import orrery.game.round.turnOrder
import orrery.game.setup.isEliminated
import orrery.game.setup.seatsPlaying
import orrery.game.sheet.Counter
import orrery.game.sheet.count
import orrery.game.sheet.faction
import orrery.game.sheet.planetsOf

data class Standing(val seat: Seat, val points: Int)

/** Where the seat stands on the score track, not below 0 and not above the target. */
fun GameState.points(seat: SeatId): Int = shown(score.sum(seat))

/** What the table sees of a [sum]. */
internal fun GameState.shown(sum: Int): Int = sum.coerceIn(0, setup.ruleset.config.vpTarget)

/** Whether a winner has been declared and the game not reopened since. */
fun GameState.isOver(): Boolean = score.winner != null

/**
 * Whether the score still bears out the declared winner: an end of the game has come for them, or no card was left to
 * reveal and nobody has more points. One the table named when it stopped early stands until somebody gets further ahead
 * of them. True while no winner is declared.
 */
fun GameState.winnerStands(): Boolean {
    val winner = score.winner ?: return true
    val open = reopened()
    val due = open.levelAtEnd().map { it.seat }.ifEmpty { listOfNotNull(open.contender()) }
    if (due.isNotEmpty()) return winner in due
    val then = score.behind ?: if (deckSpent()) 0 else return false
    return behind(winner) <= maxOf(then, 0)
}

/** How many points the best of the others has more than [seat]; below 0 where the seat leads. */
internal fun GameState.behind(seat: SeatId): Int =
    (seatsPlaying().filter { it.id != seat }.maxOfOrNull { points(it.id) } ?: 0) - points(seat)

/** Who would win if the end were taken back now. */
fun GameState.contenderOnReopening(): SeatId? = reopened().contender()

private fun GameState.reopened() = after(listOf(GameReopened))

/** Best first, the eliminated seats after all others; equal scores in table order. */
fun GameState.standings(): List<Standing> = setup.seats.map { Standing(it, points(it.id)) }
    .sortedWith(compareBy<Standing> { isEliminated(it.seat.id) }.thenByDescending { it.points })

/** As the score lists them, but the winner first, also where another seat has as many points. */
fun GameState.finalStandings(): List<Standing> = standings().sortedByDescending { it.seat.id == score.winner }

/** Public objectives of this game's boxes that are still face down. */
fun GameState.unrevealed(): List<Objective> = setup.ruleset.objectives()
    .filter { it.type == Objective.Type.Public && it.id !in score.revealed }

/** The public objectives face up, in the order they were turned, then the secrets a law has made public. */
fun GameState.revealedObjectives(): List<Objective> =
    score.revealed.mapNotNull { setup.ruleset.objective(it) } + publicisedSecrets()

/** The secrets that count as public objectives for as long as the law that elected them is in play. */
private fun GameState.publicisedSecrets(): List<Objective> {
    val names = laws().filter { setup.ruleset.publicisesElectedSecret(it.card) }
        .mapNotNull { (it.elected as? Choice.Named)?.name }
    return setup.ruleset.objectives().filter { card ->
        card.type == Objective.Type.Secret && names.any { it.equals(card.name, ignoreCase = true) }
    }
}

/** Whether [card] counts as a secret objective: it is one, and no law has made it public. */
internal fun GameState.isSecret(card: Objective): Boolean =
    card.type == Objective.Type.Secret && card !in publicisedSecrets()

fun GameState.objectiveName(id: ObjectiveId): String = setup.ruleset.objective(id)?.name ?: id.value

fun GameState.hasScored(seat: SeatId, objective: ObjectiveId): Boolean =
    score.grants.any { it.seat == seat && it.source == VpSource.Objective(objective) }

/** The secrets the seat has, scored or not. One until told otherwise, and never fewer than it has scored. */
fun GameState.secretCount(seat: SeatId): Int = maxOf(score.secretCounts[seat] ?: 1, ownSecrets(seat).size)

/** The secrets the seat has scored, those it scored for a plot card among them. */
fun GameState.scoredSecrets(seat: SeatId): List<Objective> = secretsOf(ledger(seat))

/** The scored secrets whose card the seat holds: not those it scored for a plot card. */
fun GameState.ownSecrets(seat: SeatId): List<Objective> = secretsOf(ledger(seat).filterNot { it.isPlot() })

fun GameState.scoredSecretThisRound(seat: SeatId): Boolean {
    val secrets = ownSecrets(seat).map { VpSource.Objective(it.id) }
    return ledger(seat).any { it.round == round.number && it.source in secrets }
}

/** Whether the seat got a plot card for this secret instead of a point. The card itself is another seat's. */
fun Grant.isPlot(): Boolean = source is VpSource.Objective && points == 0

private fun GameState.secretsOf(grants: List<Grant>): List<Objective> = grants
    .mapNotNull { grant -> (grant.source as? VpSource.Objective)?.let { setup.ruleset.objective(it.id) } }
    .filter { isSecret(it) }
    .distinct()

/** The secret objectives of this game's boxes, without those a law has made public. */
fun GameState.secretObjectives(): List<Objective> = setup.ruleset.objectives().filter { isSecret(it) }

/** The secrets [seat] can still score: not those it has, and not those taken. */
fun GameState.secretsToScore(seat: SeatId): List<Objective> =
    secretObjectives() - scoredSecrets(seat).toSet() - takenSecrets(seat)

/** The ability of a faction that may score what others have scored. */
private const val SCORES_TAKEN_SECRETS = "plotsplots"

/**
 * The secrets [seat] cannot score because another seat has: each card exists once. An eliminated seat's cards go back
 * into the deck.
 */
internal fun GameState.takenSecrets(seat: SeatId): Set<Objective> =
    if (mayScoreTaken(seat)) emptySet() else secretsElsewhere(seat)

/** Whether scoring [card] now gives [seat] a plot card and no point. */
internal fun GameState.givesPlot(seat: SeatId, card: Objective): Boolean =
    mayScoreTaken(seat) && card in secretsElsewhere(seat)

private fun GameState.mayScoreTaken(seat: SeatId): Boolean =
    faction(seat)?.abilities.orEmpty().any { it.id == SCORES_TAKEN_SECRETS }

private fun GameState.secretsElsewhere(seat: SeatId): Set<Objective> =
    setup.seats.filter { it.id != seat && !isEliminated(it.id) }.flatMap { ownSecrets(it.id) }.toSet()

/** The seat's live grants, oldest first. */
fun GameState.ledger(seat: SeatId): List<Grant> = score.grants.filter { it.seat == seat }

/** What the seat's live grants from [source] add up to. */
fun GameState.pointsFrom(seat: SeatId, source: VpSource): Int =
    ledger(seat).filter { it.source == source }.sumOf { it.points }

fun GameState.sourceName(source: VpSource): String = when (source) {
    is VpSource.Objective -> objectiveName(source.id)
    VpSource.Custodians -> "Custodians"
    VpSource.Imperial -> "Imperial"
    is VpSource.Named -> setup.ruleset.vpSource(source.id)?.name ?: source.id.value
    is VpSource.Manual -> source.note.ifEmpty { "By hand" }
}

private val OBJECTIVE_SOURCES = setOf("public_objective", "secret_objective")

/** The sources points can be added from by name; objectives are scored by card instead. */
fun GameState.addableSources(): List<VpSourceEntry> =
    setup.ruleset.vpSources().filter { it.vp != VpValue.Fixed(0) && it.id.value !in OBJECTIVE_SOURCES }

/** Whether the point can move to another seat or be lost. */
fun GameState.isMovable(grant: Grant): Boolean =
    grant.source is VpSource.Named && setup.ruleset.vpSource(grant.source.id)?.losable == true

/** Someone has taken the custodians token, so there are agenda phases from now on. */
fun GameState.custodiansTaken(): Boolean = score.grants.any { it.source == VpSource.Custodians && it.points > 0 }

/**
 * Who of the seats playing would win if the game ended now, by the ruleset's way to end; null once it has ended or
 * while it may not.
 */
fun GameState.contender(): SeatId? = when {
    isOver() -> null
    setup.ruleset.gameEnd() == GameEnd.FirstAtTarget -> firstAtTarget()
    else -> levelAtEnd().firstOrNull()?.seat
}

/**
 * The earliest to arrive at the target; among those arriving together, the first in the initiative order of the phase
 * they arrived in, whatever has changed since. In the agenda phase no cards are held, so that is speaker order, and
 * riders come after what the card itself gives. One status phase's points count as together: they are scored in
 * initiative order, in whatever order they are tapped.
 */
private fun GameState.firstAtTarget(): SeatId? = seatsPlaying()
    .mapNotNull { seat -> arrival(seat.id)?.let { seat.id to it } }
    .minWithOrNull(compareBy({ it.second.at }, { it.second.rider }, { it.second.place }))?.first

/** A seat level on points with the winner, and what it has to break the tie with. */
data class LevelSeat(val seat: SeatId, val tieBreak: Int)

/**
 * Where most points win after a status phase: the seats that share the most, the best tie break first and equals in
 * table order. Empty while no such end has come, and in a game that ends otherwise.
 */
fun GameState.levelAtEnd(): List<LevelSeat> {
    val end = setup.ruleset.gameEnd() as? GameEnd.MostPointsAfterStatus ?: return emptyList()
    if (isOver() || !statusIsOver()) return emptyList()
    val target = setup.ruleset.config.vpTarget
    val points = seatsPlaying().associate { it.id to pointsAtStatusEnd(it.id) }
    val most = points.values.maxOrNull() ?: 0
    if (most < target) return emptyList()
    return points.filterValues { it == most }.keys
        .map { LevelSeat(it, tieBreak(it, end.tieBreak)) }
        .sortedByDescending { it.tieBreak }
}

private fun GameState.tieBreak(seat: SeatId, rule: GalacticEvent.TieBreak?): Int = when (rule) {
    GalacticEvent.TieBreak.PlanetInfluencePlusUnspentTradeGoods ->
        // Space stations are spent like planets but are none.
        planetsOf(seat).filter { it.planet.kind != PlanetKind.SpaceStation }.sumOf { it.planet.influence } +
            count(seat, Counter.TradeGoods)

    null -> 0
}

/** A status phase is just over: its steps are done, or the table has moved on but no turn has begun. */
private fun GameState.statusIsOver(): Boolean = when (round.phase) {
    Phase.Action -> false
    Phase.Status -> stepsToDo().isEmpty()
    Phase.Agenda -> true
    Phase.Strategy -> round.number > 1
}

/**
 * The seat's points now, less what the agenda phase after that status phase moved: that waits for the next one. A
 * correction made since counts.
 */
private fun GameState.pointsAtStatusEnd(seat: SeatId): Int {
    val agendaRound = if (round.phase == Phase.Strategy) round.number - 1 else round.number
    val track = score.track(seat)
    val first = track.indexOfFirst { it.round == agendaRound && it.phase == Phase.Agenda }
    if (first < 0) return points(seat)
    val before = track.getOrNull(first - 1)?.sum ?: 0
    val after = track.last { it.round == agendaRound && it.phase == Phase.Agenda }.sum
    return shown(points(seat) - (shown(after) - shown(before)))
}

/** When a seat got to the target, whether by a rider, and its [place] in the order of that phase. */
private data class Arrival(val at: Long, val rider: Boolean, val place: Int)

/** The seat's way to the target it is still at. */
private fun GameState.arrival(seat: SeatId): Arrival? {
    val target = setup.ruleset.config.vpTarget
    val reached = score.track(seat).takeLastWhile { it.sum >= target }.firstOrNull() ?: return null
    val place = turnOrder(reached.round, reached.phase).indexOf(seat)
    if (reached.phase != Phase.Status) return Arrival(reached.at, reached.rider, place)
    val scoring = score.tracks.values.flatten()
        .filter { it.phase == Phase.Status && it.round == reached.round }
        .minOf { it.at }
    return Arrival(scoring, rider = false, place)
}

/** The stages of the public objectives agendas have added on top of the deck's ten, one for each. */
fun GameState.extraPublicStages(): List<Int> = agenda.resolved.mapNotNull {
    setup.ruleset.extraPublicStage(it.agenda.card, forWon = it.outcome == Choice.For)
}

/**
 * Whether every public objective of the deck has been turned up, so that the next reveal ends the game. Never where all
 * lie open from setup: no reveal is to come.
 */
fun GameState.deckSpent(): Boolean =
    !setup.ruleset.publicsOpenFromSetup && score.revealed.size >= setup.ruleset.publicDeck + extraPublicStages().size

/**
 * How many public objectives lie face up on the table by the rules and are not in the app: those of setup until they are
 * entered, and any a round since has turned up unrecorded. Asked before the status phase's own reveal.
 */
fun GameState.publicsToTurnUp(): Int {
    // Where all lie open from setup, an agenda has no card left to add.
    val extras = if (setup.ruleset.publicsOpenFromSetup) 0 else extraPublicStages().size
    return (setup.ruleset.publicsDue(round.number) + extras - score.revealed.size).coerceAtLeast(0)
}

/** The seat with the most points, the first in initiative among equals. */
fun GameState.leader(): SeatId = initiativeOrder().maxByOrNull { points(it) } ?: speaker()

/**
 * Whether these are the same act as [others] to whoever tapped, though the game went on in between. The number of a grant
 * counts everybody's, and a seat scores an objective once whatever that number is. For other points it is what tells the
 * same +1 tapped on two devices from two of them.
 */
fun List<GameEvent>.meanTheSameAs(others: List<GameEvent>): Boolean =
    map(GameEvent::withoutObjectiveNumber) == others.map(GameEvent::withoutObjectiveNumber)

private fun GameEvent.withoutObjectiveNumber() =
    if (this is VpGranted && source is VpSource.Objective) copy(grant = GrantId(0)) else this

/** The id for the next `VpGranted`. An act with several grants counts on from it. */
fun GameState.nextGrant(): GrantId = GrantId(score.lastGrant.number + 1)
