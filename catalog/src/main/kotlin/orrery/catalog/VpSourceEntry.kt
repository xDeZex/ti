package orrery.catalog

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** A way to gain points, or (worth 0) to change what can be scored. [timing] says when it happens. */
@Serializable
data class VpSourceEntry(
    val id: VpSourceId,
    val name: String,
    val category: Category,
    val vp: VpValue,
    @SerialName("expansion") val box: Box,
    @SerialName("when") val timing: String,
    val losable: Boolean,
    val confidence: Confidence,
    val limit: String? = null,
    val note: String? = null,
) {
    @Serializable
    enum class Category {
        @SerialName("objective")
        Objective,

        @SerialName("mecatol")
        Mecatol,

        @SerialName("strategy_card")
        StrategyCard,

        @SerialName("promissory_note")
        PromissoryNote,

        @SerialName("action_card")
        ActionCard,

        @SerialName("agenda_directive")
        AgendaDirective,

        @SerialName("agenda_law")
        AgendaLaw,

        @SerialName("relic")
        Relic,

        @SerialName("legendary_planet")
        LegendaryPlanet,

        @SerialName("galactic_event")
        GalacticEvent,
    }

    @Serializable
    enum class Confidence {
        @SerialName("high")
        High,

        @SerialName("medium")
        Medium,
    }
}

/** What a source is worth: a number, or our words for a value that depends on the game. */
@Serializable(with = VpValueSerializer::class)
sealed interface VpValue {
    data class Fixed(val points: Int) : VpValue

    data class Varies(val rule: String) : VpValue
}

internal object VpValueSerializer : KSerializer<VpValue> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("orrery.catalog.VpValue", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): VpValue {
        val value = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive
        if (value.isString) return VpValue.Varies(value.content)
        return VpValue.Fixed(checkNotNull(value.intOrNull) { "vp is neither a whole number nor text: $value" })
    }

    override fun serialize(encoder: Encoder, value: VpValue) = when (value) {
        is VpValue.Fixed -> encoder.encodeInt(value.points)
        is VpValue.Varies -> encoder.encodeString(value.rule)
    }
}
