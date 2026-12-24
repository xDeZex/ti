package orrery.sync

import okio.ByteString

/** Digits and letters without I, L, O and U: five bits each. */
private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
private const val LENGTH = 8
private const val BYTES = LENGTH * 5 / 8

/** Eight characters; [toString] shows "K7QM-2XRP". */
class JoinCode private constructor(internal val characters: String) {
    override fun toString() = characters.chunked(LENGTH / 2).joinToString("-")

    override fun equals(other: Any?) = other is JoinCode && other.characters == characters

    override fun hashCode() = characters.hashCode()

    companion object {
        /** [random] must be secure and at least five bytes long. */
        fun of(random: ByteString): JoinCode {
            require(random.size >= BYTES) { "a join code takes $BYTES random bytes" }
            val bits = (0 until BYTES).fold(0L) { bits, i -> (bits shl 8) or (random[i].toLong() and 0xff) }
            val characters = CharArray(LENGTH) { ALPHABET[(bits shr (5 * (LENGTH - 1 - it))).toInt() and 31] }
            return JoinCode(String(characters))
        }

        /** Takes any case, spaces and dashes, O for zero and I or L for one. */
        fun parse(typed: String): JoinCode? {
            val characters = typed.filterNot { it.isWhitespace() || it == '-' }
                .map {
                    when (val c = it.uppercaseChar()) {
                        'O' -> '0'
                        'I', 'L' -> '1'
                        else -> c
                    }
                }
                .joinToString("")
            return if (characters.length == LENGTH && characters.all { it in ALPHABET }) JoinCode(characters) else null
        }
    }
}
