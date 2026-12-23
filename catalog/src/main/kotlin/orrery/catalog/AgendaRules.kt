package orrery.catalog

private val ARGENT = FactionId("argent")
private val NEKRO = FactionId("nekro")
private val MUTINY = AgendaId("mutiny")
private val SEED_OF_AN_EMPIRE = AgendaId("seed_empire")
private val MISCOUNT = AgendaId("miscount")
private val IMPERIAL_RIDER = VpSourceId("imp_rider")

/** Who an agenda card moves points for when it is resolved. */
enum class AgendaPoints {
    /** A point to the elected player. */
    ElectedPlayer,

    /** A point to whoever controls the elected planet, which the table has to say. */
    PlanetController,

    /** Everyone who voted For gains a point when For wins and loses one when Against does. */
    ForVoters,

    /** A point to everyone tied for the most points when For wins, for the fewest when Against does. */
    LeadersOrTrailers,
}

/** Whether this faction votes before everyone else, also as speaker. */
fun Ruleset.votesFirst(faction: FactionId?): Boolean = faction == ARGENT

/** Whether this faction casts votes at all. */
fun Ruleset.mayVote(faction: FactionId?): Boolean = faction != NEKRO

/** Null for a card that moves no points. */
fun Ruleset.agendaPoints(card: Agenda): AgendaPoints? = when {
    !card.grantsVp -> null
    card.id == MUTINY -> AgendaPoints.ForVoters
    card.id == SEED_OF_AN_EMPIRE -> AgendaPoints.LeadersOrTrailers
    card.outcome == AgendaOutcome.ElectPlayer -> AgendaPoints.ElectedPlayer
    card.outcome == AgendaOutcome.ElectPlanet -> AgendaPoints.PlanetController
    else -> null
}

/** Whether electing a law discards it. Miscount Disclosed only has it voted on again. */
fun Ruleset.repealsElectedLaw(card: AgendaId?): Boolean = card != MISCOUNT

/** Where the point for a correct Imperial Rider comes from. */
fun Ruleset.imperialRiderSource(): VpSourceId = IMPERIAL_RIDER
