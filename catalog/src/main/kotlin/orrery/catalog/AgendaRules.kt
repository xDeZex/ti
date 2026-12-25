package orrery.catalog

private val REPRESENTATIVE_GOVERNMENT = setOf(AgendaId("rep_govt"), AgendaId("representative_government"))
private val CHECKS_AND_BALANCES = AgendaId("checks")
private val SUPPORT_FOR_THE_THRONE = VpSourceId("sftt")
private val ARGENT = FactionId("argent")
internal val NEKRO = FactionId("nekro")
private val MUTINY = AgendaId("mutiny")
private val SEED_OF_AN_EMPIRE = AgendaId("seed_empire")
private val CLASSIFIED = AgendaId("classified")
private val MISCOUNT = AgendaId("miscount")
private val INCENTIVE = AgendaId("incentive")
private val CENSURE = AgendaId("censure")
private val NEW_CONSTITUTION = AgendaId("constitution")
private val PUBLIC_EXECUTION = AgendaId("execution")
private const val POLITICS_RIDER = "Politics Rider"
private val IMPERIAL_RIDER = VpSourceId("imp_rider")

/** A round has this many agendas; a card can add more. */
const val AGENDAS_PER_ROUND = 2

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

/** Whether everyone casts one vote and no planets give votes while this law is in play. */
fun Ruleset.givesOneVoteEach(card: AgendaId?): Boolean = card in REPRESENTATIVE_GOVERNMENT

/** Whether a player who chooses a strategy card gives it to another one while this law is in play. */
fun Ruleset.givesPicksAway(card: AgendaId?): Boolean = card == CHECKS_AND_BALANCES

/** The votes this faction adds for each player in the game, once it casts any: Argent's Zeal. */
fun Ruleset.votesPerPlayer(faction: FactionId?): Int = if (faction == ARGENT) 1 else 0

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

/**
 * The stage of the public objective [card] adds on top of the deck's cards: Incentive Program adds a stage I when For
 * wins and a stage II when Against does. Null for every other card.
 */
fun Ruleset.extraPublicStage(card: AgendaId?, forWon: Boolean): Int? = when {
    card != INCENTIVE -> null
    forWon -> 1
    else -> 2
}

/** Whether the secret objective elected with [card] counts as public while the law is in play. */
fun Ruleset.publicisesElectedSecret(card: AgendaId?): Boolean = card == CLASSIFIED

/**
 * The source of the point that goes wherever this card goes, and with it when the card leaves play. Null for a card
 * whose points stay with whoever got them.
 */
fun Ruleset.pointLeavingWith(card: AgendaId?): VpSourceId? =
    card?.takeIf { it == CENSURE }?.let { agenda(it)?.vpSourceId }

/** The points of Support for the Throne, a note that leaves the game with the player who gave it. */
fun Ruleset.supportSource(): VpSourceId = SUPPORT_FOR_THE_THRONE

/** Whether For on this card discards every law in play. */
fun Ruleset.discardsAllLaws(card: AgendaId?): Boolean = card == NEW_CONSTITUTION

/**
 * Whether the player elected on this card gives up the speaker token, if holding it, and has no votes for the rest of
 * the agenda phase.
 */
fun Ruleset.executesElected(card: AgendaId?): Boolean = card == PUBLIC_EXECUTION

/** Where the point for a correct Imperial Rider comes from. */
fun Ruleset.imperialRiderSource(): VpSourceId = IMPERIAL_RIDER

/** The rider that moves the speaker token when it comes true, by the name it is recorded with. */
fun Ruleset.speakerRider(): String = POLITICS_RIDER
