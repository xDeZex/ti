package orrery.sync

private const val PREFIX = "orrery://join/"
private const val VERSION = 1

/** Far more than any invitation of this version takes. */
private const val MAX_LINK = 200
private const val MAX_ADDRESSES = 4

/** Below are the ports of a machine's own services, where no Orrery listens. */
private val PORTS = 1024..65_535

/** No sign and no leading zero, which some would read as another number. */
private val NUMBER = "(0|[1-9][0-9]{0,4})"
private val ADDRESS = Regex("$NUMBER\\.$NUMBER\\.$NUMBER\\.$NUMBER:$NUMBER")

/** What a link says, which anyone may have written. */
sealed interface InvitationLink {
    /** Of a later format than this app knows. */
    data object Newer : InvitationLink

    /** A link of ours that says nothing that can be used. */
    data object Broken : InvitationLink

    companion object {
        /** Null when [link] is no invitation to Orrery at all. */
        fun read(link: String): InvitationLink? {
            if (!link.startsWith(PREFIX)) return null
            if (link.length > MAX_LINK) return Broken
            val parts = link.removePrefix(PREFIX).split('/')
            val version = parts.first().takeIf { it.length <= 4 && it.all { c -> c in '0'..'9' } }?.toIntOrNull()
            if (version != null && version > VERSION) return Newer
            if (version != VERSION || parts.size != 3) return Broken
            val (_, characters, list) = parts
            // Only as written here: what a person may type, a link need not.
            val code = JoinCode.parse(characters)?.takeIf { it.characters == characters } ?: return Broken
            val addresses = list.split(',')
            if (addresses.size > MAX_ADDRESSES || !addresses.all(::isLocal)) return Broken
            return Invitation(addresses, code)
        }
    }
}

/**
 * Where a host is and its code, as a link another device can open. The addresses are IPv4 numbers of a private or
 * link-local network with a port, never a name: a link cannot send a device anywhere else.
 */
data class Invitation(val addresses: List<String>, val code: JoinCode) : InvitationLink {
    init {
        require(addresses.size in 1..MAX_ADDRESSES && addresses.all(::isLocal)) { "not an invitation: $addresses" }
    }

    /** "orrery://join/1/K7QM2XRP/192.168.1.20:47800,10.0.0.2:47800" */
    val link: String get() = "$PREFIX$VERSION/${code.characters}/${addresses.joinToString(",")}"

    companion object {
        /** Of the [addresses] a host has, the first that a link may carry; null when there is none. */
        fun of(addresses: List<String>, code: JoinCode): Invitation? =
            addresses.filter(::isLocal).take(MAX_ADDRESSES).takeIf { it.isNotEmpty() }?.let { Invitation(it, code) }
    }
}

private fun isLocal(address: String): Boolean = isNumbered(address) { a, b ->
    a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
}

/**
 * Whether one device may tell another to go to [address]: as a link may, or the other device itself, which leads
 * nowhere outside it.
 */
internal fun mayBeTold(address: String): Boolean = isLocal(address) || isNumbered(address) { a, _ -> a == 127 }

/** An IPv4 address and port whose first two numbers [ofNetwork] takes. */
private fun isNumbered(address: String, ofNetwork: (Int, Int) -> Boolean): Boolean {
    val numbers = ADDRESS.matchEntire(address)?.groupValues?.drop(1)?.map(String::toInt) ?: return false
    val (a, b, c, d) = numbers
    return ofNetwork(a, b) && maxOf(b, c, d) <= 255 && numbers.last() in PORTS
}
