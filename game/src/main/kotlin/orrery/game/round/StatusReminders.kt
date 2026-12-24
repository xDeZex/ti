package orrery.game.round

import orrery.catalog.AgendaId
import orrery.catalog.StatusRules
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.Law
import orrery.game.frontier.breakthrough
import orrery.game.frontier.hasBreakthrough
import orrery.game.log.GameState
import orrery.game.setup.nameOf
import orrery.game.setup.seatsPlaying
import orrery.game.sheet.faction
import orrery.game.sheet.ownedTechs
import orrery.game.sheet.techName

/**
 * What differs from the norm at [step], a line each: who does more, and what a law caps. Told from the factions, the
 * laws in play and the recorded technologies. Recording technologies is optional, so a line never says what the rest
 * of the table does.
 */
fun GameState.statusReminders(step: StatusStep): List<String> = when (step) {
    StatusStep.ScoreObjectives -> mitosis()
    StatusStep.DrawActionCards -> extraDraws() + coexisting() + handLimit()
    StatusStep.GainCommandTokens -> extraTokens() + fleetLimit()
    StatusStep.ReturnStrategyCards -> ministerOfPolicy()
    else -> emptyList()
}

/** What one player does differently, and the cards that say so. */
private data class Exception(val what: String, val cards: List<String>)

/** One line for all who do the same for the same reason, in table order. */
private fun GameState.lines(of: (SeatId) -> Exception?): List<String> = seatsPlaying()
    .mapNotNull { seat -> of(seat.id)?.let { seat.id to it } }
    .groupBy({ it.second }, { nameOf(it.first) })
    .map { (exception, names) -> "${names.joinToString()}: ${exception.what} (${exception.cards.joinToString()})" }

/** The name of the seat's faction ability [id], null where its faction has none such. */
private fun GameState.ability(seat: SeatId, id: String): String? = faction(seat)?.abilities?.find { it.id == id }?.name

private fun GameState.extraDraws() = lines { seat ->
    val motivator = StatusRules.neuralMotivator.takeIf { it in ownedTechs(seat) }?.let(::techName)
    val scheming = ability(seat, StatusRules.SCHEMING)
    val kept = if (motivator != null) StatusRules.NEURAL_MOTIVATOR_DRAWS else StatusRules.DRAWS
    val what = when {
        scheming == null -> "$kept".takeIf { motivator != null }

        motivator != null -> "${kept + StatusRules.SCHEMING_CARDS}, then discards ${StatusRules.SCHEMING_CARDS}"

        // Without the technology on record the count is not told: the player may hold it all the same.
        else -> "+${StatusRules.SCHEMING_CARDS}, then discards ${StatusRules.SCHEMING_CARDS}"
    }
    what?.let { Exception(it, listOfNotNull(motivator, scheming)) }
}

private fun GameState.extraTokens() = lines { seat ->
    val metabolism = StatusRules.hyperMetabolism.takeIf { it in ownedTechs(seat) }?.let(::techName)
    val versatile = ability(seat, StatusRules.VERSATILE)
    val extra = if (versatile != null) StatusRules.VERSATILE_TOKENS else 0
    val what = when {
        metabolism != null -> "${StatusRules.HYPER_METABOLISM_TOKENS + extra}"

        // As above: "+1" holds whether or not the technology is on record.
        versatile != null -> "+$extra"

        else -> null
    }
    what?.let { Exception(it, listOfNotNull(metabolism, versatile)) }
}

private fun GameState.mitosis() = seatsPlaying().mapNotNull { seat ->
    ability(seat.id, StatusRules.MITOSIS)?.let {
        "As the phase starts, ${seat.name} places ${StatusRules.MITOSIS_INFANTRY} infantry ($it)"
    }
}

private fun GameState.coexisting() = seatsPlaying()
    .filter { hasBreakthrough(it.id) && breakthrough(it.id)?.id == StatusRules.slumberstate }
    .map {
        "For each player coexisting with ${it.name}, both draw +${StatusRules.SLUMBERSTATE_CARDS} " +
            "(${breakthrough(it.id)?.name})"
    }

private fun GameState.handLimit() = votedFor(StatusRules.executiveSanctions).map { law ->
    val free = seatsPlaying().filter { ability(it.id, StatusRules.CRAFTY) != null }
    val except = free.joinToString("") { ", not for ${it.name}" }
    "Hand limit ${StatusRules.SANCTIONS_HAND}$except (${law.name})"
}

private fun GameState.fleetLimit() = votedFor(StatusRules.fleetRegulations).map {
    "At most ${StatusRules.REGULATIONS_FLEET} fleet tokens (${it.name})"
}

private fun GameState.ministerOfPolicy() = agenda.laws.filter { it.card == StatusRules.ministerOfPolicy }
    .mapNotNull { law ->
        val owner = (law.elected as? Choice.Player)?.seat?.takeIf { seat -> seatsPlaying().any { it.id == seat } }
            ?: return@mapNotNull null
        val scheming = ability(owner, StatusRules.SCHEMING)
        val draws = if (scheming == null) {
            "${StatusRules.MINISTER_DRAWS}"
        } else {
            "${StatusRules.MINISTER_DRAWS + StatusRules.SCHEMING_CARDS}, then discards ${StatusRules.SCHEMING_CARDS}"
        }
        val cards = listOfNotNull(law.name, scheming).joinToString()
        "As the phase ends, ${nameOf(owner)} draws $draws ($cards)"
    }

private fun GameState.votedFor(card: AgendaId): List<Law> =
    agenda.laws.filter { it.card == card && it.elected == Choice.For }
