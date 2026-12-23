package orrery.testkit

import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.agenda.abstain
import orrery.game.agenda.castVote
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.agenda.removeLaw
import orrery.game.agenda.resolveAgenda
import orrery.game.agenda.voter
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase

fun Script.agendaPhase() = act { listOf(PhaseEntered(Phase.Agenda)) }

fun Script.openAgenda(
    name: String = "",
    type: AgendaType = AgendaType.Directive,
    outcome: AgendaOutcome = AgendaOutcome.ForAgainst,
) = act { openAgenda(name, type, outcome) }

/** Opens the catalog's card with this [id], whether or not the game's boxes hold it. */
fun Script.openCard(id: String) = act { openAgenda(CATALOG.agendas.single { it.id.value == id }) }

/** Without a [seat], the voter's. */
fun Script.vote(choice: Choice, votes: Int, seat: SeatId? = null) =
    act { (seat ?: voter())?.let { castVote(choice, votes, it) }.orEmpty() }

fun Script.rider(seat: SeatId, prediction: Choice, imperial: Boolean = false, bars: Boolean = false) =
    act { playRider(seat, prediction, imperial, bars = bars) }

fun Script.abstain(seat: SeatId? = null) = act { (seat ?: voter())?.let { abstain(it) }.orEmpty() }

fun Script.resolve(outcome: Choice, pointTo: SeatId? = null) = act { resolveAgenda(outcome, pointTo) }

fun Script.removeLaw(law: LawId) = act { removeLaw(law) }
