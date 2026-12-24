package orrery.app

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.log.GameState
import orrery.game.score.standings
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.store.isOwnVersion

private val TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

/**
 * A saved game in a list. [game] is null when nothing of the game can be read. [lastPlayed] is in epoch milliseconds,
 * null when no record could be read. A [damaged] game cannot be read to its end, so [game] may be behind what was
 * played; statistics leave it out.
 */
data class GameEntry(val id: GameId, val game: GameState?, val lastPlayed: Long?, val damaged: Boolean = game == null) {
    /** A damaged game claims no winner: what was played after the damage is not known. */
    val winner: Seat? get() = game?.takeIf { !damaged }?.let { it.score.winner?.let(it::seat) }

    /** Every seat with its points, best first. */
    val standings: String? get() = game?.standings()?.joinToString(", ") { "${it.seat.name} ${it.points}" }

    /** When it was last played, as a list says it; null when no record could be read. */
    val played: String? get() = lastPlayed?.let(Instant::ofEpochMilli)
        ?.let { "Last played ${TIME.format(it.atZone(ZoneId.systemDefault()))}" }

    /** Kept when this device's copy of a shared game had gone another way. The others go on in the shared one. */
    val isOwnVersion: Boolean get() = id.isOwnVersion

    /** What a list calls the game; [won] words one that is over. */
    fun title(won: (winner: String, round: Int) -> String): String =
        if (isOwnVersion) "${standing(won)} · this device's version" else standing(won)

    private fun standing(won: (winner: String, round: Int) -> String): String {
        val game = game ?: return "Unreadable game"
        val round = game.round.number
        if (damaged) return "Partly unreadable, round $round"
        val winner = game.score.winner ?: return "Round $round"
        return won(game.nameOf(winner), round)
    }
}
