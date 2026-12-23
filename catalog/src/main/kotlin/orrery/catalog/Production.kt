package orrery.catalog

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A unit's Production value. In JSON a number, or `"resources+N"`. */
@Serializable(with = ProductionSerializer::class)
sealed interface Production {
    data class Fixed(val units: Int) : Production

    /** The resources of the planet the unit is on, plus [bonus]. */
    data class ResourcesPlus(val bonus: Int) : Production
}

/** JSON only, because one field holds either a number or a formula. */
internal object ProductionSerializer : KSerializer<Production> {
    private const val PREFIX = "resources+"

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("orrery.catalog.Production", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Production {
        val json = decoder as? JsonDecoder ?: throw SerializationException("production can only be read from JSON")
        val value =
            json.decodeJsonElement() as? JsonPrimitive
                ?: throw SerializationException("production must be a value")
        val production =
            if (value.isString) {
                value.content
                    .takeIf { it.startsWith(PREFIX) }
                    ?.removePrefix(PREFIX)
                    ?.toIntOrNull()
                    ?.let { Production.ResourcesPlus(it) }
            } else {
                value.intOrNull?.let { Production.Fixed(it) }
            }
        return production ?: throw SerializationException("unknown production: ${value.content}")
    }

    override fun serialize(encoder: Encoder, value: Production) {
        when (value) {
            is Production.Fixed -> encoder.encodeInt(value.units)
            is Production.ResourcesPlus -> encoder.encodeString("$PREFIX${value.bonus}")
        }
    }
}
