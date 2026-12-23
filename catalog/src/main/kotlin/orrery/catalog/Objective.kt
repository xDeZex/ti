package orrery.catalog

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/** A public or secret objective card. [stage] is null for a secret, [revised] names the box that reworded it. */
@Serializable
data class Objective(
    val id: ObjectiveId,
    val name: String,
    val type: Type,
    val stage: Int? = null,
    val phase: ScoringPhase,
    val vp: Int,
    @SerialName("expansion") val box: Box,
    val condition: String,
    val check: ObjectiveCheck,
    val revised: Box? = null,
) {
    @Serializable
    enum class Type {
        @SerialName("public")
        Public,

        @SerialName("secret")
        Secret,
    }

    @Serializable
    enum class ScoringPhase {
        @SerialName("status")
        Status,

        @SerialName("action")
        Action,

        @SerialName("agenda")
        Agenda,
    }
}

/**
 * What an [Objective] asks for, in a form progress can be computed from. A `count` is the threshold to reach.
 * The `Event` kinds are moments that board state cannot show, so the player confirms them.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("kind")
sealed interface ObjectiveCheck {
    @Serializable
    @SerialName("planets_controlled")
    data class PlanetsControlled(val count: Int, val filter: PlanetFilter) : ObjectiveCheck

    @Serializable
    @SerialName("planets_with_trait")
    data class PlanetsWithTrait(val trait: Trait, val count: Int) : ObjectiveCheck

    /** Planets that all share one trait, whichever it is. */
    @Serializable
    @SerialName("planets_same_trait")
    data class PlanetsSameTrait(val count: Int) : ObjectiveCheck

    /** The summed [value] of controlled planets; nothing is spent. */
    @Serializable
    @SerialName("planet_value_sum")
    data class PlanetValueSum(val value: PlanetValue, val count: Int) : ObjectiveCheck

    /** Distinct planets that hold your structures. */
    @Serializable
    @SerialName("planets_with_structures")
    data class PlanetsWithStructures(val count: Int, val filter: PlanetFilter) : ObjectiveCheck

    @Serializable
    @SerialName("planets_with_unit")
    data class PlanetsWithUnit(val unit: UnitKind, val count: Int) : ObjectiveCheck

    /** Planets in or next to the home systems of different other players. */
    @Serializable
    @SerialName("planets_near_distinct_other_homes")
    data class PlanetsNearDistinctOtherHomes(val count: Int) : ObjectiveCheck

    /** [count] is the number of neighbours you need to have strictly more planets than. */
    @Serializable
    @SerialName("more_planets_than_neighbors")
    data class MorePlanetsThanNeighbors(val count: Int) : ObjectiveCheck

    @Serializable
    @SerialName("unit_upgrade_techs")
    data class UnitUpgradeTechs(val count: Int) : ObjectiveCheck

    /** At least [colors] technology colours with [perColor] technologies each. */
    @Serializable
    @SerialName("techs_by_color")
    data class TechsByColor(@SerialName("per_color") val perColor: Int, val colors: Int) : ObjectiveCheck

    @Serializable
    @SerialName("faction_techs")
    data class FactionTechs(val count: Int) : ObjectiveCheck

    /** Paid when scoring. */
    @Serializable
    @SerialName("spend")
    data class Spend(val resource: Currency, val count: Int) : ObjectiveCheck

    /** All three amounts paid at once. */
    @Serializable
    @SerialName("spend_all")
    data class SpendAll(val resources: Int, val influence: Int, @SerialName("trade_goods") val tradeGoods: Int) :
        ObjectiveCheck

    @Serializable
    @SerialName("structures")
    data class Structures(val count: Int) : ObjectiveCheck

    /** Units of any of the listed kinds, anywhere on the board. */
    @Serializable
    @SerialName("units_on_board")
    data class UnitsOnBoard(val units: List<UnitKind>, val count: Int) : ObjectiveCheck

    /** Units of any of the listed kinds in any of the listed places. */
    @Serializable
    @SerialName("units_in_location")
    data class UnitsInLocation(val units: List<UnitKind>, val where: List<Location>, val count: Int) : ObjectiveCheck

    /** Systems that match any tag in [where] and hold your [units]. */
    @Serializable
    @SerialName("systems_occupied")
    data class SystemsOccupied(val count: Int, val where: List<SystemTag>, val units: Presence) : ObjectiveCheck

    /** Ships other than fighters, all in one system. */
    @Serializable
    @SerialName("non_fighter_ships_in_system")
    data class NonFighterShipsInSystem(val count: Int) : ObjectiveCheck

    /** Ships in systems that together cover every listed wormhole. */
    @Serializable
    @SerialName("ships_in_wormholes")
    data class ShipsInWormholes(val wormholes: List<Wormhole>) : ObjectiveCheck

    /** Systems holding both your ship and another player's space dock. */
    @Serializable
    @SerialName("ships_with_enemy_space_dock")
    data class ShipsWithEnemySpaceDock(val count: Int) : ObjectiveCheck

    /** Control of Mecatol Rex with [count] ships in its system. */
    @Serializable
    @SerialName("mecatol_with_ships")
    data class MecatolWithShips(val count: Int) : ObjectiveCheck

    /** Ground forces on one planet that has none of your [without] units. */
    @Serializable
    @SerialName("ground_forces_on_planet")
    data class GroundForcesOnPlanet(val count: Int, val without: UnitKind) : ObjectiveCheck

    /** The total production of your units in one system. */
    @Serializable
    @SerialName("production_in_system")
    data class ProductionInSystem(val count: Int) : ObjectiveCheck

    /** Systems where you and another player each control a planet. */
    @Serializable
    @SerialName("shared_system_planet")
    data class SharedSystemPlanet(val count: Int) : ObjectiveCheck

    @Serializable
    @SerialName("foreign_promissory_in_play")
    data class ForeignPromissoryInPlay(val count: Int) : ObjectiveCheck

    @Serializable
    @SerialName("neighbors")
    data class Neighbors(val count: NeighborCount) : ObjectiveCheck

    @Serializable
    @SerialName("laws_in_play")
    data class LawsInPlay(val count: Int) : ObjectiveCheck

    /** Destroying a player's last [target] during the combat [step]. */
    @Serializable
    @SerialName("event_destroy_last")
    data class EventDestroyLast(val target: Target, val step: CombatStep) : ObjectiveCheck

    @Serializable
    @SerialName("event_destroy_unit")
    data class EventDestroyUnit(val units: List<UnitKind>) : ObjectiveCheck

    @Serializable
    @SerialName("event_elected")
    data object EventElected : ObjectiveCheck

    @Serializable
    @SerialName("event_last_to_pass")
    data object EventLastToPass : ObjectiveCheck

    @Serializable
    @SerialName("event_lose_planet")
    data class EventLosePlanet(val where: LostPlanet) : ObjectiveCheck

    @Serializable
    @SerialName("event_space_combat_end")
    data class EventSpaceCombatEnd(@SerialName("non_fighter_ships") val nonFighterShips: Int) : ObjectiveCheck

    /** Winning a combat under [requires]; [combat] is null when either kind of combat will do. */
    @Serializable
    @SerialName("event_win_combat")
    data class EventWinCombat(val requires: CombatCondition, val combat: Combat? = null) : ObjectiveCheck

    @Serializable
    enum class PlanetFilter {
        @SerialName("non_home")
        NonHome,

        @SerialName("other_home")
        OtherHome,

        @SerialName("tech_specialty")
        TechSpecialty,

        @SerialName("attachment")
        Attachment,

        @SerialName("legendary")
        Legendary,
    }

    @Serializable
    enum class Trait {
        @SerialName("cultural")
        Cultural,

        @SerialName("hazardous")
        Hazardous,

        @SerialName("industrial")
        Industrial,
    }

    @Serializable
    enum class PlanetValue {
        @SerialName("resources")
        Resources,

        @SerialName("influence")
        Influence,
    }

    @Serializable
    enum class Currency {
        @SerialName("resources")
        Resources,

        @SerialName("influence")
        Influence,

        @SerialName("trade_goods")
        TradeGoods,

        @SerialName("command_tokens")
        CommandTokens,

        @SerialName("action_cards")
        ActionCards,

        @SerialName("relic_fragments")
        RelicFragments,
    }

    /** A kind of unit, whichever faction's version or upgrade it is. */
    @Serializable
    enum class UnitKind {
        @SerialName("flagship")
        Flagship,

        @SerialName("war_sun")
        WarSun,

        @SerialName("dreadnought")
        Dreadnought,

        @SerialName("pds")
        Pds,

        @SerialName("space_dock")
        SpaceDock,

        @SerialName("mech")
        Mech,
    }

    @Serializable
    enum class Location {
        @SerialName("mecatol")
        Mecatol,

        @SerialName("other_home")
        OtherHome,
    }

    @Serializable
    enum class SystemTag {
        @SerialName("any")
        Anywhere,

        @SerialName("no_planets")
        NoPlanets,

        @SerialName("legendary")
        Legendary,

        @SerialName("mecatol")
        Mecatol,

        @SerialName("anomaly")
        Anomaly,

        @SerialName("adjacent_anomaly")
        AdjacentAnomaly,

        @SerialName("adjacent_mecatol")
        AdjacentMecatol,

        @SerialName("adjacent_other_home")
        AdjacentOtherHome,

        @SerialName("edge_non_own_home")
        EdgeNotOwnHome,

        @SerialName("wormhole_nexus")
        WormholeNexus,
    }

    @Serializable
    enum class Presence {
        @SerialName("any")
        AnyUnits,

        @SerialName("ships")
        Ships,
    }

    @Serializable
    enum class Wormhole {
        @SerialName("alpha")
        Alpha,

        @SerialName("beta")
        Beta,
    }

    @Serializable
    enum class NeighborCount {
        /** Every other player. */
        @SerialName("all")
        All,
    }

    @Serializable
    enum class Target {
        @SerialName("fighters")
        Fighters,

        @SerialName("non_fighter_ships")
        NonFighterShips,

        @SerialName("ground_forces")
        GroundForces,
    }

    @Serializable
    enum class CombatStep {
        @SerialName("space_cannon_offense")
        SpaceCannonOffense,

        @SerialName("bombardment")
        Bombardment,

        @SerialName("anti_fighter_barrage")
        AntiFighterBarrage,
    }

    @Serializable
    enum class LostPlanet {
        @SerialName("home_system")
        HomeSystem,
    }

    @Serializable
    enum class CombatCondition {
        @SerialName("in_anomaly")
        InAnomaly,

        @SerialName("held_opponent_promissory")
        HeldOpponentPromissory,

        @SerialName("opponent_has_most_vp")
        OpponentHasMostVp,

        @SerialName("in_other_home")
        InOtherHome,

        @SerialName("own_flagship_survives")
        OwnFlagshipSurvives,
    }

    @Serializable
    enum class Combat {
        @SerialName("space")
        Space,
    }
}
