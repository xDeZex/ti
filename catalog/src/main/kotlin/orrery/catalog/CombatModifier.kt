package orrery.catalog

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/**
 * Something that changes a combat, or the setup of one.
 *
 * [current] is false for a printing that a later one replaced, named by [supersededBy].
 * [inCombatCalculator] is false for entries kept only for reference.
 * [spentInFirstRound]: it is played for one round, which the engine takes to be the first.
 * [onlyFor] is the one side that can have it, or null for either.
 * [forAnyPlayer]: its owner can use it on the units of any player, also from outside the fight.
 */
@Serializable
data class CombatModifier(
    val id: CombatModifierId,
    val name: String,
    val kind: ModifierKind,
    val owner: ModifierOwner,
    @SerialName("expansion") val box: Box,
    val scope: CombatScope,
    @SerialName("window")
    @Serializable(with = CombatWindowsSerializer::class)
    val windows: List<CombatWindow>,
    val effects: List<CombatEffect>,
    val cost: ModifierCost? = null,
    val summary: String,
    val current: Boolean,
    val inCombatCalculator: Boolean,
    val supersededBy: CombatModifierId? = null,
    val spentInFirstRound: Boolean = false,
    val onlyFor: CombatRole? = null,
    val forAnyPlayer: Boolean = false,
)

/** A side of a combat. The attacker is the active player. */
@Serializable
enum class CombatRole {
    @SerialName("attacker")
    Attacker,

    @SerialName("defender")
    Defender,
}

@Serializable
enum class ModifierKind {
    @SerialName("faction_ability")
    FactionAbility,

    @SerialName("technology")
    Technology,

    @SerialName("action_card")
    ActionCard,

    @SerialName("promissory_note")
    PromissoryNote,

    @SerialName("leader")
    Leader,

    @SerialName("breakthrough")
    Breakthrough,

    @SerialName("relic")
    Relic,

    @SerialName("agenda")
    Agenda,

    @SerialName("anomaly")
    Anomaly,

    @SerialName("unit_ability")
    UnitAbility,

    @SerialName("galactic_event")
    GalacticEvent,
}

@Serializable
enum class CombatScope {
    @SerialName("space")
    Space,

    @SerialName("ground")
    Ground,

    @SerialName("both")
    Both,
}

/**
 * Who holds the effect. Notes, commanders and relics can be used by others, so this is not a limit on who may
 * apply it.
 */
@Serializable(with = ModifierOwnerSerializer::class)
sealed interface ModifierOwner {
    data class OfFaction(val faction: FactionId) : ModifierOwner

    /** Not a single faction id: the factions file has one entry per Keleres variant. */
    data object Keleres : ModifierOwner

    /** Any player who has the card, technology or relic, or is in the anomaly. */
    data object Anyone : ModifierOwner

    /** A galactic event, on for the whole table. */
    data object Everyone : ModifierOwner

    /** An agenda law in play. */
    data object Law : ModifierOwner

    /** The player an agenda elected. */
    data object Elected : ModifierOwner

    data object Defender : ModifierOwner
}

internal object ModifierOwnerSerializer : KSerializer<ModifierOwner> {
    private val shared =
        mapOf(
            "keleres" to ModifierOwner.Keleres,
            "any" to ModifierOwner.Anyone,
            "all" to ModifierOwner.Everyone,
            "law" to ModifierOwner.Law,
            "elected" to ModifierOwner.Elected,
            "defender" to ModifierOwner.Defender,
        )

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ModifierOwner", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): ModifierOwner {
        val code = decoder.decodeString()
        return shared[code] ?: ModifierOwner.OfFaction(FactionId(code))
    }

    override fun serialize(encoder: Encoder, value: ModifierOwner) {
        val code =
            when (value) {
                is ModifierOwner.OfFaction -> value.faction.value
                else -> shared.entries.first { it.value == value }.key
            }
        encoder.encodeString(code)
    }
}

/** When the effect applies or is used. The classification is ours. */
@Serializable
enum class CombatWindow {
    @SerialName("passive")
    Passive,

    @SerialName("any")
    AnyTime,

    @SerialName("action")
    Action,

    @SerialName("agenda")
    Agenda,

    @SerialName("startOfTurn")
    StartOfTurn,

    @SerialName("activation")
    Activation,

    @SerialName("movement")
    Movement,

    @SerialName("afterMovement")
    AfterMovement,

    @SerialName("beforeSpaceCannon")
    BeforeSpaceCannon,

    @SerialName("spaceCannonOffense")
    SpaceCannonOffense,

    @SerialName("spaceCannonDefense")
    SpaceCannonDefense,

    @SerialName("unitAbilityRoll")
    UnitAbilityRoll,

    @SerialName("afterUnitAbilityRoll")
    AfterUnitAbilityRoll,

    @SerialName("antiFighterBarrage")
    AntiFighterBarrage,

    @SerialName("bombardment")
    Bombardment,

    @SerialName("startOfInvasion")
    StartOfInvasion,

    @SerialName("commitGroundForces")
    CommitGroundForces,

    @SerialName("startOfCombat")
    StartOfCombat,

    @SerialName("startOfSpaceCombat")
    StartOfSpaceCombat,

    @SerialName("startOfGroundCombat")
    StartOfGroundCombat,

    @SerialName("startOfRound")
    StartOfRound,

    @SerialName("startOfSpaceRound")
    StartOfSpaceRound,

    @SerialName("startOfSpaceRound1")
    StartOfFirstSpaceRound,

    @SerialName("startOfGroundRound")
    StartOfGroundRound,

    @SerialName("startOrEndOfRound")
    StartOrEndOfRound,

    @SerialName("announceRetreats")
    AnnounceRetreats,

    @SerialName("afterRetreatDeclared")
    AfterRetreatDeclared,

    @SerialName("retreat")
    Retreat,

    @SerialName("beforeSpaceRoll")
    BeforeSpaceRoll,

    @SerialName("diceRoll")
    DiceRoll,

    @SerialName("afterRoll")
    AfterRoll,

    @SerialName("afterSpaceRoll")
    AfterSpaceRoll,

    @SerialName("afterAnyDie")
    AfterAnyDie,

    @SerialName("beforeAssignHits")
    BeforeAssignHits,

    @SerialName("onOwnSustain")
    OnOwnSustain,

    @SerialName("afterSustain")
    AfterSustain,

    @SerialName("afterOpponentSustain")
    AfterOpponentSustain,

    @SerialName("onDestroyed")
    OnDestroyed,

    @SerialName("afterUnitDestroyed")
    AfterUnitDestroyed,

    @SerialName("afterShipDestroyed")
    AfterShipDestroyed,

    @SerialName("afterLastShipDestroyed")
    AfterLastShipDestroyed,

    @SerialName("endOfRoundAfterAssign")
    EndOfRoundAfterAssign,

    @SerialName("endOfRound")
    EndOfRound,

    @SerialName("endOfSpaceRound")
    EndOfSpaceRound,

    @SerialName("endOfGroundRound")
    EndOfGroundRound,

    @SerialName("endOfCombat")
    EndOfCombat,
}

/** The data writes two windows as one comma-separated string. */
internal object CombatWindowsSerializer :
    JsonTransformingSerializer<List<CombatWindow>>(ListSerializer(CombatWindow.serializer())) {
    override fun transformDeserialize(element: JsonElement): JsonElement = when (element) {
        is JsonPrimitive -> JsonArray(element.content.split(",").map(::JsonPrimitive))
        else -> element
    }
}

/** What using the effect costs; [Exhaust] and [Purge] apply to the card itself. */
@Serializable
enum class ModifierCost {
    @SerialName("exhaust")
    Exhaust,

    @SerialName("purge")
    Purge,

    @SerialName("2 influence")
    TwoInfluence,

    @SerialName("2 trade goods")
    TwoTradeGoods,

    @SerialName("4 resources")
    FourResources,
}
