package orrery.game.event

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.catalog.AgendaId
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.VpSourceId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId

@Serializable
sealed interface AgendaEvent : GameEvent

/**
 * A card is on the table and voting on it begins. [name] may be left empty. [card] is set when it was picked from
 * the catalog, which then also says [type] and [outcome].
 */
@Serializable
@SerialName("agendaOpened")
data class AgendaOpened(
    val name: String = "",
    val card: AgendaId? = null,
    val type: AgendaType = AgendaType.Directive,
    val outcome: AgendaOutcome = AgendaOutcome.ForAgainst,
) : AgendaEvent

/** A null [choice] is an abstention. */
@Serializable
@SerialName("voteCast")
data class VoteCast(val seat: SeatId, val choice: Choice? = null, val votes: Int = 0) : AgendaEvent

/** The seat's vote on the open agenda is this one now, in place of the one it cast. A null [choice] is an abstention. */
@Serializable
@SerialName("voteChanged")
data class VoteChanged(val seat: SeatId, val choice: Choice? = null, val votes: Int = 0) : AgendaEvent

/** [card] is set where the agenda was voted on hidden, and says which it turned out to be. */
@Serializable
@SerialName("agendaResolved")
data class AgendaResolved(val outcome: Choice, val card: AgendaId? = null) : AgendaEvent

/** A law stays in play. [elected] is For, or what the table elected. */
@Serializable
@SerialName("lawEnacted")
data class LawEnacted(val law: LawId, val name: String, val elected: Choice, val card: AgendaId? = null) : AgendaEvent

/** Repealed or otherwise discarded. Points it granted stay. */
@Serializable
@SerialName("lawRemoved")
data class LawRemoved(val law: LawId) : AgendaEvent

/**
 * A rider or other prediction, played before the vote. [source] is set when being right is worth a point. A rider keeps
 * its player from voting on the agenda: one with a [source] always, another when [barsVote] says so.
 */
@Serializable
@SerialName("riderPlayed")
data class RiderPlayed(
    val seat: SeatId,
    val prediction: Choice,
    val name: String = "",
    val source: VpSourceId? = null,
    val barsVote: Boolean = false,
) : AgendaEvent
