package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.agenda.abstain
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.choices
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.agenda.removeLaw
import orrery.game.agenda.resolveAgenda
import orrery.game.agenda.voter
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.LawEnacted
import orrery.game.event.LawRemoved
import orrery.game.event.RiderPlayed
import orrery.game.event.VoteCast
import orrery.game.event.VoteChanged
import orrery.game.log.GameState

internal val agendaMoves = Moves(
    sensible = listOf(
        { openAgenda() },
        { random -> openAgenda(CATALOG.agendas.random(random)) },
        { random -> voter()?.let { castVote(fittingChoice(random), random.nextInt(0..8), it) }.orEmpty() },
        { voter()?.let { abstain(it) }.orEmpty() },
        { random ->
            val cast = agenda.open?.votes?.randomOrNull(random)
            val choice = if (random.nextBoolean()) fittingChoice(random) else null
            cast?.let { changeVote(choice, random.nextInt(0..8), it.seat) }.orEmpty()
        },
        { random -> castVote(fittingChoice(random), random.nextInt(0..8), anySeat(random)) },
        { random ->
            playRider(anySeat(random), fittingChoice(random), random.nextBoolean(), bars = random.nextBoolean())
        },
        { random -> resolveAgenda(fittingChoice(random), anySeat(random).takeIf { random.nextBoolean() }) },
        { random -> resolveAgenda(fittingChoice(random), was = CATALOG.agendas.random(random).id) },
        { random -> agenda.laws.randomOrNull(random)?.let { removeLaw(it.id) }.orEmpty() },
    ),
    senseless = listOf(
        { random ->
            val card = CATALOG.agendas.random(random)
            val id = card.id.takeIf { random.nextBoolean() }
            val type = AgendaType.entries.random(random)
            listOf(AgendaOpened(card.name, id, type, AgendaOutcome.entries.random(random)))
        },
        { random ->
            val choice = if (random.nextBoolean()) anyChoice(random) else null
            listOf(VoteCast(strangeSeat(random), choice, random.nextInt(-3..9)))
        },
        { random ->
            val choice = if (random.nextBoolean()) anyChoice(random) else null
            listOf(VoteChanged(strangeSeat(random), choice, random.nextInt(-3..9)))
        },
        { random -> listOf(AgendaResolved(anyChoice(random))) },
        { random -> listOf(AgendaResolved(anyChoice(random), CATALOG.agendas.random(random).id)) },
        { random -> listOf(RiderPlayed(strangeSeat(random), anyChoice(random), barsVote = random.nextBoolean())) },
        { random -> listOf(LawEnacted(strangeLaw(random), "Law", anyChoice(random))) },
        { random -> listOf(LawRemoved(strangeLaw(random))) },
    ),
)

private fun anyChoice(random: Random): Choice = when (random.nextInt(4)) {
    0 -> Choice.For
    1 -> Choice.Against
    2 -> Choice.Player(strangeSeat(random))
    else -> Choice.Named(listOf("", "Bereg", " Jord ").random(random))
}

/** Mostly one the open agenda offers, or a new name where names are elected. */
private fun GameState.fittingChoice(random: Random): Choice =
    choices().takeIf { it.isNotEmpty() && random.nextInt(4) > 0 }?.random(random) ?: anyChoice(random)

private fun strangeLaw(random: Random) = LawId(random.nextInt(-1..20))
