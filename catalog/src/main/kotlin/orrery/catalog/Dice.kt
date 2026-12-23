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

/** How many dice a unit rolls in combat. In JSON a number, or `"opponentNonFighterShips"`. */
@Serializable(with = DiceSerializer::class)
sealed interface Dice {
    data class Fixed(val count: Int) : Dice

    /** One die for each of the opponent's ships that is not a fighter, counted when rolling. */
    data object PerOpponentNonFighterShip : Dice
}

/** JSON only, because one field holds either a number or a word. */
internal object DiceSerializer : KSerializer<Dice> {
    private const val PER_SHIP = "opponentNonFighterShips"

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("orrery.catalog.Dice", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Dice {
        val json = decoder as? JsonDecoder ?: throw SerializationException("dice can only be read from JSON")
        val value = json.decodeJsonElement() as? JsonPrimitive ?: throw SerializationException("dice must be a value")
        if (value.isString && value.content == PER_SHIP) return Dice.PerOpponentNonFighterShip
        val count = value.intOrNull.takeUnless { value.isString }
        return Dice.Fixed(count ?: throw SerializationException("unknown dice: ${value.content}"))
    }

    override fun serialize(encoder: Encoder, value: Dice) {
        when (value) {
            is Dice.Fixed -> encoder.encodeInt(value.count)
            Dice.PerOpponentNonFighterShip -> encoder.encodeString(PER_SHIP)
        }
    }
}
