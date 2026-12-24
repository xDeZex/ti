package orrery.sync

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.event.GameEvent

/** Raised when a device with the old number would misunderstand one with the new. */
const val PROTOCOL = 2

/** What travels between two devices that have proved to each other that they know the code. */
@Serializable
sealed interface Message

/** From a joined device to the host. */
@Serializable
sealed interface ToHost : Message

/** From the host to a joined device. */
@Serializable
sealed interface ToGuest : Message

/** How much of a game a device has: the number of its whole lines, the header included, and their hash. */
@Serializable
data class Copy(val game: GameId, val lines: Int, val hash: String)

/**
 * Who hosts: [host] is a random id of the device that does, and [term] counts how often a game's hosting has been taken
 * over. Of two that claim to host the same game, the greater one does.
 */
@Serializable
data class Reign(val term: Int, val host: String) : Comparable<Reign> {
    /** One that can have come about, and that another can come after. */
    internal val sound: Boolean get() = term in 1..MOST_TERMS && host.length <= LONGEST_ID

    override fun compareTo(other: Reign): Int = compareValuesBy(this, other, { it.term }, { it.host })
}

private const val MOST_TERMS = 1_000_000
private const val LONGEST_ID = 64

/**
 * The first message of every connection, whether it is the first one or not.
 *
 * @property copy null for a device that has no game to go on with
 * @property reign the last one it knew of [copy], its own when it hosts that itself; null when it knew none
 * @property at where the host of [reign] can be reached, for one that has not heard of it
 * @property can what the app supports beside the log, by name
 */
@Serializable
@SerialName("hello")
data class Hello(
    val protocol: Int,
    val copy: Copy? = null,
    val reign: Reign? = null,
    val can: List<String> = emptyList(),
    val at: List<String> = emptyList(),
) : ToHost

/** What a tap asks for. The host gives it its time. */
@Serializable
sealed interface Wish

@Serializable
@SerialName("do")
data class Do(val events: List<GameEvent>) : Wish

@Serializable
@SerialName("undo")
data class TakeBack(val acts: Int) : Wish

@Serializable
@SerialName("redo")
data object BringBack : Wish

/** What a host reads of a wish that its app is too old for. */
@Serializable
@SerialName("unreadable")
data object Unreadable : Wish

/** [wish] was made of the game as it stood after [base] lines, and counts only if that is still all there is. */
@Serializable
@SerialName("propose")
data class Propose(val id: Int, val base: Int, val wish: Wish) : ToHost

/** Asks for the host's time; [sent] is the asking device's own and comes back unchanged. */
@Serializable
@SerialName("ask")
data class AskTime(val sent: Long) : ToHost

/**
 * From a device whose copy begins with all the host has: the lines after the first [from], in one message or several, up
 * to the [of] it has. The host puts what it lacks into its file and sends it to all as [Lines], this device included;
 * otherwise it says [Declined].
 */
@Serializable
@SerialName("rest")
data class Rest(val from: Int, val lines: List<String>, val of: Int) : ToHost

/**
 * The answer to a [Hello] that is taken. The [Lines] follow until the device has the [lines] the host has: those after
 * its copy when that was of this [game], and else all of them.
 *
 * @property can as in [Hello]
 * @property apart the copy was of this game but is not how the host's begins, so all lines follow: it went another way,
 * or further, which the device finds out
 */
@Serializable
@SerialName("welcome")
data class Welcome(
    val game: GameId,
    val lines: Int,
    val reign: Reign,
    val can: List<String> = emptyList(),
    val apart: Boolean = false,
) : ToGuest

/** Lines of the game's file as they are there, each without its line break, after the first [from] ones. */
@Serializable
@SerialName("lines")
data class Lines(val from: Int, val lines: List<String>) : ToGuest

/** The host's app cannot read the [Rest] it was sent, or has no room for it: its own version stays the game. */
@Serializable
@SerialName("declined")
data object Declined : ToGuest

@Serializable
enum class Refusal {
    /** The log has moved on since. The lines that did it are sent before this. */
    @SerialName("stale")
    Stale,

    /** The host could not save it, or its game takes no acts. */
    @SerialName("notSaved")
    NotSaved,

    /** The host's app is too old for it. */
    @SerialName("unreadable")
    Unreadable,
}

/** Answers every [Propose], after the lines it led to. [refusal] is null when it was taken. */
@Serializable
@SerialName("answer")
data class Answer(val id: Int, val refusal: Refusal? = null) : ToGuest

@Serializable
@SerialName("time")
data class Time(val sent: Long, val host: Long) : ToGuest

@Serializable
enum class Parting {
    /** The two apps speak different protocols. */
    @SerialName("protocol")
    Protocol,

    /** Another device has taken over since, and this one goes to it as well. */
    @SerialName("outdated")
    Outdated,

    /** The host could not save the [Rest] it was sent, which is not to be lost for that. */
    @SerialName("notSaved")
    NotSaved,

    /** The host stopped sharing. */
    @SerialName("closed")
    Closed,

    /** A message that could not be read, from an app with newer events or a broken one. */
    @SerialName("unreadable")
    Unreadable,
}

/** The [Topic] with which a host says where it can be reached, one address to a line, the likeliest first. */
internal const val ADDRESSES = "addresses"
private const val MOST_ADDRESSES = 8

internal fun addressTopic(addresses: List<String>) = Topic(ADDRESSES, addresses.joinToString("\n"))

/** What another device said, short of what it may not send this one to: see [mayBeTold]. */
internal fun Topic.addresses(): List<String> = body.split('\n').addresses()

internal fun List<String>.addresses(): List<String> = filter(::mayBeTold).take(MOST_ADDRESSES)

/**
 * The [Topic] that says who plays where, as the indices of seats: "0,3". A joined device says its own seats with it, and
 * the host those that some other device than the one it tells has claimed.
 */
internal const val CLAIMS = "claims"
private const val MOST_SEATS = 8
private const val LONGEST_CLAIMS = 64

internal fun claimsTopic(seats: Set<SeatId>) = Topic(CLAIMS, seats.map { it.index }.sorted().joinToString(","))

/** Null for what this app cannot read, which is to change nothing. Whether the game has the seats is not known here. */
internal fun Topic.claims(): Set<SeatId>? {
    if (body.isEmpty()) return emptySet()
    if (body.length > LONGEST_CLAIMS) return null
    val seats = body.split(',').map { it.toIntOrNull() }
    return if (seats.all { it in 0 until MOST_SEATS }) seats.filterNotNull().map(::SeatId).toSet() else null
}

/**
 * The [Topic] about the battle that is fought in the game. What stands in it is the app's affair: a host passes it on as
 * it is, so it can hold one that its own app does not know.
 */
internal const val BATTLE = "battle"

/** Whether a joined device can say [battle] to its host. What a host is told fits into its own messages too. */
fun battleFits(battle: String): Boolean = Topic(BATTLE, battle).encode().size <= MAX_PROPOSAL

/**
 * The [Topic] that says, right before a goodbye, that the host shares on under a new code. A topic, because an app that
 * does not know it passes it over, where it could not read a new [Parting].
 */
internal const val NEW_CODE = "newCode"

/** Something beside the log, such as a battle. One whose [name] the app does not know is ignored. */
@Serializable
@SerialName("topic")
data class Topic(val name: String, val body: String) :
    ToHost,
    ToGuest

/** The last message of a connection that the host ends. [protocol] is the host's, always written: another app has another. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@SerialName("bye")
data class Bye(val why: Parting, @EncodeDefault val protocol: Int = PROTOCOL) : ToGuest
