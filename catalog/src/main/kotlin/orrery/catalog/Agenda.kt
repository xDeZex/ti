package orrery.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AgendaType {
    @SerialName("law")
    Law,

    @SerialName("directive")
    Directive,
}

/** What the table votes on. */
@Serializable
enum class AgendaOutcome {
    @SerialName("for_against")
    ForAgainst,

    @SerialName("elect_player")
    ElectPlayer,

    @SerialName("elect_planet")
    ElectPlanet,

    @SerialName("elect_secret_objective")
    ElectSecretObjective,

    @SerialName("elect_law")
    ElectLaw,

    @SerialName("elect_strategy_card")
    ElectStrategyCard,

    /** The outcomes of the next card, which the voters do not see. */
    @SerialName("hidden_agenda")
    HiddenAgenda,
}

/** Where a law stays once it is passed. */
@Serializable
enum class LawPlacement {
    @SerialName("planet")
    Planet,

    @SerialName("player")
    Player,

    @SerialName("common")
    Common,
}

@Serializable
enum class AgendaLimit {
    @SerialName("fleet_pool")
    FleetPool,

    @SerialName("action_card_hand")
    ActionCardHand,

    @SerialName("pds_per_planet")
    PdsPerPlanet,
}

@Serializable
enum class AgendaRedraw {
    @SerialName("no_laws_in_play")
    NoLawsInPlay,

    @SerialName("no_scored_secrets")
    NoScoredSecrets,
}

@Serializable
enum class PlanetExclusion {
    @SerialName("home_system")
    HomeSystem,

    @SerialName("mecatol_rex")
    MecatolRex,
}

/**
 * [removedWithPok] takes a base card out of the deck when Prophecy of Kings is in play. [planetTrait] narrows an
 * [AgendaOutcome.ElectPlanet] vote, null meaning any planet. [vpSourceId] is set for cards that give or take points
 * or change what can be scored; only the former have [grantsVp].
 */
@Serializable
data class Agenda(
    val id: AgendaId,
    val name: String,
    val type: AgendaType,
    val outcome: AgendaOutcome,
    @SerialName("expansion") val box: Box,
    val removedWithPok: Boolean,
    val current: Boolean,
    val grantsVp: Boolean,
    val summary: String,
    val lawPlacement: LawPlacement? = null,
    val planetTrait: PlanetTrait? = null,
    val planetExcludes: List<PlanetExclusion> = emptyList(),
    val changesLimit: AgendaLimit? = null,
    val redrawIf: AgendaRedraw? = null,
    val supersededBy: AgendaId? = null,
    val vpSourceId: VpSourceId? = null,
)
