package orrery.store

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import orrery.game.GameId
import orrery.game.SeatId

/** What this device is to a game that several devices may share. */
@Serializable
enum class Role {
    /** The game is this device's alone. */
    @SerialName("none")
    None,

    @SerialName("hosts")
    Hosts,

    /** The game is another device's, and this one has a copy, which it must not add to by itself. */
    @SerialName("follows")
    Follows,

    /** What was known is lost, so the game may be another device's. Never saved. */
    @SerialName("unknown")
    Unknown,
}

/**
 * How this device takes part in the sharing of one game. It outlives the process, and ends when somebody says so.
 *
 * @property code what lets a device in, as it is shown; empty before the game is shared
 * @property term with [host], who hosts, as the host said it
 * @property offset how far the time of the game is ahead of this device's, in milliseconds
 * @property addresses where the host can be reached, the one to try first in front
 * @property port where this device hosted last; 0 for never
 * @property claims whose players play on this device; empty for the shared table, null until somebody has said
 * @property lostAt the time of the game when the connection to the host was lost; 0 while there is one, and when that is
 *   not known because the process died first
 * @property battles whether the host shares the battle too, as it said last; an app before that says nothing
 * @property newCode the host has said that it shares on under another code, and this device has not joined with it yet;
 *   an app before that says nothing and, when it writes the file, forgets it
 * @property common how many lines of the game are from before this device took over; 0 where it did not
 * @property commonWith the host whose game those lines are. On a device that follows, only while what it has is not the
 *   game of [host]: it hosted itself, gave way and has not reached that one yet
 */
@Serializable
data class Membership(
    val role: Role = Role.None,
    val code: String = "",
    val term: Int = 0,
    val host: String = "",
    val offset: Long = 0,
    val addresses: List<String> = emptyList(),
    val port: Int = 0,
    val claims: List<SeatId>? = null,
    val lostAt: Long = 0,
    val battles: Boolean = false,
    val newCode: Boolean = false,
    val common: Int = 0,
    val commonWith: String = "",
)

/**
 * The [Membership] of every game that has one. Use one per file; any thread may.
 *
 * Without a file nothing was ever shared, and every game is this device's own. A file that is there but cannot be read
 * is another matter: a copy taken for an own game would silently go another way. So every game without an entry is
 * [Role.Unknown] from then on, until somebody says what it is.
 */
class MembershipFile(private val fileSystem: FileSystem, private val path: Path) {
    /**
     * @property deleted of the games trashed last, for when one is brought back
     * @property lost an earlier file could not be read
     */
    @Serializable
    private data class Saved(
        val games: Map<GameId, Membership> = emptyMap(),
        val deleted: Map<GameId, Membership> = emptyMap(),
        val lost: Boolean = false,
    )

    fun of(id: GameId): Membership = synchronized(this) {
        val saved = try {
            read()
        } catch (_: IOException) {
            Saved(lost = true)
        }
        saved.games[id] ?: Membership(if (saved.lost) Role.Unknown else Role.None)
    }

    /** On the disk itself when it returns. @throws okio.IOException when it cannot be saved; it is then as it was */
    fun put(id: GameId, membership: Membership) {
        require(membership.role != Role.Unknown) { "nobody can be unknown on purpose" }
        update { it.copy(games = it.games + (id to membership)) }
    }

    /**
     * [id] was started here. Writes nothing unless it could be taken for a game that is not known.
     *
     * @throws okio.IOException
     */
    fun started(id: GameId) = update { if (it.lost) it.copy(games = it.games + (id to Membership())) else it }

    /** The game [id] is in the trash. @throws okio.IOException */
    fun trashed(id: GameId) = update { saved ->
        val gone = saved.games[id] ?: return@update saved
        val deleted = (saved.deleted - id + (id to gone)).entries.toList().takeLast(TRASHED_KEPT)
        saved.copy(games = saved.games - id, deleted = deleted.associate { it.toPair() })
    }

    /** The game [id] is about to come back from the trash, as what it was. @throws okio.IOException */
    fun restored(id: GameId) = update { saved ->
        val back = saved.deleted[id] ?: return@update saved
        saved.copy(games = saved.games + (id to back), deleted = saved.deleted - id)
    }

    private fun update(change: (Saved) -> Saved): Unit = synchronized(this) {
        val before = read()
        val after = change(before)
        if (after != before) fileSystem.replace(path, json.encodeToString(after))
    }

    /** @throws okio.IOException when the disk does not give it, which says nothing about what is in it */
    private fun read(): Saved {
        if (!fileSystem.exists(path)) return Saved()
        val text = fileSystem.read(path) { readUtf8() }
        return try {
            json.decodeFromString<Saved>(text)
        } catch (_: IllegalArgumentException) { // SerializationException, and whatever else a damaged file makes
            Saved(lost = true)
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
