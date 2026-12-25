package orrery.catalog

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/** A number in an effect: written out, or a [Variable] the engine works out from the game. */
@Serializable(with = AmountSerializer::class)
sealed interface Amount {
    data class Fixed(val value: Int) : Amount

    data class Variable(val rule: AmountRule) : Amount
}

/** How a number that is not written out is found. */
@Serializable
enum class AmountRule {
    @SerialName("all")
    All,

    @SerialName("+1 or -1")
    PlusOrMinusOne,

    @SerialName("upTo2Ships")
    UpToTwoShips,

    @SerialName("copy of each enemy ship destroyed")
    CopyOfEachEnemyShipDestroyed,

    @SerialName("flagship + up to 2 cruisers/destroyers")
    FlagshipAndUpToTwoCruisersOrDestroyers,

    @SerialName("stored ships")
    StoredShips,

    @SerialName("galvanizedGroundForcesPresent")
    GalvanizedGroundForcesPresent,

    @SerialName("opponentNonFighterShips")
    OpponentNonFighterShips,

    @SerialName("perForeignToken")
    PerForeignToken,

    @SerialName("afbHitsBeyondFighters")
    BarrageHitsBeyondFighters,

    @SerialName("distinctOwnShipTypesInCombat")
    DistinctOwnShipTypesInCombat,

    @SerialName("supportForTheThroneCardsInOpponentPlayArea")
    SupportForTheThroneCardsInOpponentPlayArea,

    @SerialName("nonHomeSystemsWithOwnPlanet")
    NonHomeSystemsWithOwnPlanet,

    @SerialName("unitCombatValue")
    UnitCombatValue,

    @SerialName("destroyedShipCombatValue")
    DestroyedShipCombatValue,

    @SerialName("destroyedGalvanizedUnitCombatValue")
    DestroyedGalvanizedUnitCombatValue,
}

internal object AmountSerializer : KSerializer<Amount> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Amount", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Amount {
        check(decoder is JsonDecoder) { "amounts are only read from JSON" }
        val element = decoder.decodeJsonElement()
        val primitive = element.jsonPrimitive
        return if (primitive.isString) {
            Amount.Variable(decoder.json.decodeFromJsonElement(AmountRule.serializer(), primitive))
        } else {
            Amount.Fixed(primitive.int)
        }
    }

    override fun serialize(encoder: Encoder, value: Amount) {
        when (value) {
            is Amount.Fixed -> encoder.encodeInt(value.value)
            is Amount.Variable -> encoder.encodeSerializableValue(AmountRule.serializer(), value.rule)
        }
    }
}

/** A kind of dice roll. */
@Serializable
enum class RollType {
    @SerialName("combat")
    Combat,

    @SerialName("afb")
    AntiFighterBarrage,

    @SerialName("spaceCannon")
    SpaceCannon,

    @SerialName("bombardment")
    Bombardment,

    /** One die for each ship of an ambush. It is neither a combat roll nor a unit ability, so nothing modifies it. */
    @SerialName("ambush")
    Ambush,
}

/** Whose units or rolls an effect acts on, from the holder's side. */
@Serializable
enum class EffectTarget {
    @SerialName("self")
    Self,

    @SerialName("opponent")
    Opponent,

    @SerialName("both")
    Both,

    @SerialName("any")
    Anyone,

    @SerialName("opponentShips")
    OpponentShips,

    @SerialName("opponentGroundForces")
    OpponentGroundForces,

    @SerialName("opponentUnitsEnteringOwnHome")
    OpponentUnitsEnteringOwnHome,

    @SerialName("groundForce")
    GroundForce,
}

/** Which units an effect is about. */
@Serializable
enum class UnitSelector {
    @SerialName("self")
    Self,

    @SerialName("ships")
    Ships,

    @SerialName("cruiser")
    Cruiser,

    @SerialName("destroyer")
    Destroyer,

    @SerialName("dreadnought")
    Dreadnought,

    @SerialName("fighter")
    Fighter,

    @SerialName("infantry")
    Infantry,

    @SerialName("mech")
    Mech,

    @SerialName("pds")
    Pds,

    @SerialName("war_sun")
    WarSun,

    @SerialName("allShips")
    AllShips,

    @SerialName("allInfantry")
    AllInfantry,

    @SerialName("nonFighterShip")
    NonFighterShip,

    @SerialName("nonFighterShips")
    NonFighterShips,

    @SerialName("anyShip")
    AnyShip,

    @SerialName("nonStructure")
    NonStructure,

    @SerialName("sustainCapable")
    SustainCapable,

    @SerialName("committed")
    Committed,

    @SerialName("galvanized")
    Galvanized,

    @SerialName("oneChosenUnit")
    OneChosenUnit,

    @SerialName("oneChosenShip")
    OneChosenShip,

    @SerialName("oneChosenGroundForce")
    OneChosenGroundForce,

    @SerialName("oneNonFighterShip")
    OneNonFighterShip,

    @SerialName("shipThatJustSustained")
    ShipThatJustSustained,

    @SerialName("shipOfSameType")
    ShipOfSameType,

    @SerialName("one ship without Sustain")
    OneShipWithoutSustain,

    @SerialName("one nonFighter ship per hit event")
    OneNonFighterShipPerHitEvent,

    @SerialName("infantry in space area")
    InfantryInSpaceArea,

    @SerialName("own mechs in system")
    OwnMechsInSystem,

    @SerialName("ownOtherShips")
    OwnOtherShips,

    @SerialName("own non-fighter ships without Bombardment")
    OwnNonFighterShipsWithoutBombardment,

    @SerialName("own infantry on planet")
    OwnInfantryOnPlanet,

    @SerialName("ground forces on planet")
    GroundForcesOnPlanet,

    @SerialName("defender ships in nebula")
    DefenderShipsInNebula,

    @SerialName("fighters without move in asteroid field")
    ImmobileFightersInAsteroidField,
}

/** The ground forces that [CombatEffect.AddUnits] brings. */
@Serializable
enum class GroundAddition {
    @SerialName("infantry")
    Infantry,

    @SerialName("mech")
    Mech,

    @SerialName("from adjacent planets")
    FromAdjacentPlanets,
}

/** A unit ability, or a group of them. */
@Serializable
enum class UnitAbility {
    @SerialName("sustainDamage")
    SustainDamage,

    @SerialName("spaceCannon")
    SpaceCannon,

    @SerialName("antiFighterBarrage")
    AntiFighterBarrage,

    @SerialName("bombardment")
    Bombardment,

    @SerialName("planetaryShield")
    PlanetaryShield,

    @SerialName("production")
    Production,

    @SerialName("deploy")
    Deploy,

    @SerialName("fragile")
    Fragile,

    @SerialName("technological_singularity")
    TechnologicalSingularity,

    @SerialName("allPrintedExceptSustain")
    AllPrintedExceptSustain,

    @SerialName("allUnitAbilities")
    All,

    @SerialName("otherFlagshipText")
    OtherFlagshipText,
}

/** A printed value that one unit lends to another. */
@Serializable
enum class UnitStat {
    @SerialName("sustainDamage")
    SustainDamage,

    @SerialName("combat")
    Combat,

    @SerialName("antiFighterBarrage")
    AntiFighterBarrage,
}

/** Where a granted ability is used from. */
@Serializable
enum class AbilitySource {
    @SerialName("Custodia Vigilia planet")
    CustodiaVigiliaPlanet,

    @SerialName("own space dock in or adjacent")
    SpaceDockInOrAdjacent,

    @SerialName("own space docks")
    SpaceDocks,

    @SerialName("Elysium")
    Elysium,

    @SerialName("player")
    Player,

    @SerialName("carried structure")
    CarriedStructure,
}

/**
 * What must hold for an effect to apply. The engine or the user decides whether it does. [least] is the number that a
 * condition asks for, and [opponent] the faction, where the engine reads them.
 */
@Serializable
enum class EffectCondition(val least: Int? = null, val opponent: FactionId? = null) {
    @SerialName("defending own planet")
    DefendingOwnPlanet,

    @SerialName("system with own planet")
    SystemWithOwnPlanet,

    @SerialName("not in ground combat")
    NotInGroundCombat,

    @SerialName("own nonFighterShips>=3")
    ThreeOrMoreOwnNonFighterShips(least = 3),

    @SerialName(">=1 infantry destroyed by this bombardment")
    BombardmentDestroyedInfantry,

    @SerialName("opponent produced >=1 hit this ground round")
    OpponentHitThisGroundRound,

    @SerialName("played by defender")
    PlayedByDefender,

    @SerialName("invasion")
    Invasion,

    @SerialName("movement step")
    MovementStep,

    @SerialName("vs the moving ships")
    AgainstMovingShips,

    @SerialName("vs own ships in system")
    AgainstOwnShipsInSystem,

    @SerialName("cultural planet")
    CulturalPlanet,

    @SerialName("planet has own structure")
    PlanetHasOwnStructure,

    @SerialName("system has wormhole and own ship")
    SystemHasWormholeAndOwnShip,

    @SerialName("active breach")
    ActiveBreach,

    @SerialName("unit did not use Sustain this round")
    UnitDidNotSustainThisRound,

    @SerialName("opponent holds a plot token")
    OpponentHoldsPlotToken,

    @SerialName("opponent has >=2 ground forces")
    OpponentHasTwoOrMoreGroundForces,

    @SerialName("opponent is puppeted")
    OpponentIsPuppeted,

    @SerialName("opponent is Sardakk")
    OpponentIsSardakk(opponent = FactionId("sardakk")),

    @SerialName("Mecatol Rex system, own home, or legendary planet system")
    MecatolHomeOrLegendarySystem,

    @SerialName("in The Fracture")
    InTheFracture,

    @SerialName("opponent token not in fleet pool")
    OpponentTokenNotInFleetPool,

    @SerialName("opponent has X/Y token")
    OpponentHasAssimilatorToken,
}

/** A side of a [CombatEffect.ReplaceUnit]: [count] units of the kind [unit]. */
@Serializable
enum class ReplacementUnit(val unit: UnitId, val count: Int = 1) {
    @SerialName("infantry")
    Infantry(UnitId("infantry")),

    @SerialName("own infantry (mech with Moyin's Ashes)")
    OwnInfantryOrMech(UnitId("infantry")),

    @SerialName("cruiser")
    Cruiser(UnitId("cruiser")),

    @SerialName("cruiser2")
    UpgradedCruiser(UnitId("cruiser2")),

    @SerialName("dreadnought")
    Dreadnought(UnitId("dreadnought")),

    @SerialName("mentak_cruiser3")
    MentakCruiser3(UnitId("mentak_cruiser3")),

    @SerialName("letnev_mech")
    LetnevMech(UnitId("letnev_mech")),

    @SerialName("4 mechs")
    FourNaazMechs(UnitId("naaz_mech"), 4),

    @SerialName("naaz_mech")
    NaazMech(UnitId("naaz_mech")),

    @SerialName("naaz_mech_space")
    NaazMechInSpace(UnitId("naaz_mech_space")),

    @SerialName("naaz_voltron")
    NaazVoltron(UnitId("naaz_voltron")),
}

/** What an effect does away from the dice. */
@Serializable
enum class OutsideAction {
    @SerialName("destroy PDS")
    DestroyPds,

    @SerialName("destroy ship")
    DestroyShip,

    @SerialName("destroy infantry")
    DestroyInfantry,

    @SerialName("exhaust planets")
    ExhaustPlanets,

    @SerialName("add destroyer")
    AddDestroyer,

    @SerialName("add fighters")
    AddFighters,

    @SerialName("add neutral ships")
    AddNeutralShips,
}

/** Which dice a reroll covers. */
@Serializable
enum class RerollScope {
    @SerialName("all")
    All,

    @SerialName("anyOwnDice")
    AnyOwnDice,
}

/** What [CombatEffect.PreventUse] shields when it names no ability. */
@Serializable
enum class ProtectedUnits {
    @SerialName("units on planet")
    UnitsOnPlanet,
}

/** A limit on hits that names no target. */
@Serializable
enum class AssignmentRule {
    @SerialName("immune to unit ability hits")
    ImmuneToUnitAbilityHits,
}

/** A change to the retreat rules. */
@Serializable
enum class RetreatRule {
    @SerialName("emptyAdjacentAllowed")
    EmptyAdjacentAllowed,
}

/** How a combat ends. */
@Serializable
enum class CombatResult {
    @SerialName("draw")
    Draw,
}

/** A step an effect jumps to. */
@Serializable
enum class CombatStep {
    @SerialName("commitGroundForces")
    CommitGroundForces,
}

/** What [CombatEffect.CostToCommit] is paid in. */
@Serializable
enum class CostUnit {
    @SerialName("influence")
    Influence,
}

/** The ability that cancels the hit. */
@Serializable
enum class Via {
    @SerialName("sustain")
    SustainDamage,
}

/** What follows a reroll that misses. */
@Serializable
enum class SacrificePenalty {
    @SerialName("destroy each unit that rerolled and produced no hit")
    DestroyRerollersThatMissed,
}

/** A detail the other fields cannot hold. */
@Serializable
enum class ModifierNote {
    @SerialName("whole invasion combat")
    WholeInvasionCombat,
}

/** What a successful roll does besides hitting. */
@Serializable
enum class FollowUp {
    @SerialName("opponent destroys that many ships")
    OpponentDestroysThatManyShips,
}

/** The unit whose values are lent. */
@Serializable
enum class BorrowedFrom {
    @SerialName("nomadFlagship")
    NomadFlagship,
}

/** The data writes one value as a plain string and several as a list. */
internal object UnitAbilitiesSerializer : JsonTransformingSerializer<List<UnitAbility>>(
    ListSerializer(UnitAbility.serializer()),
) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        element as? JsonArray ?: JsonArray(listOf(element))
}

/** The data writes one value as a plain string and several as a list. */
internal object UnitSelectorsSerializer : JsonTransformingSerializer<List<UnitSelector>>(
    ListSerializer(UnitSelector.serializer()),
) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        element as? JsonArray ?: JsonArray(listOf(element))
}

/** Who picks what is hit or destroyed. */
@Serializable
enum class Chooser {
    @SerialName("owner")
    Owner,

    @SerialName("opponent")
    Opponent,
}
