package orrery.store

import orrery.catalog.Catalog
import orrery.catalog.FactionId
import orrery.catalog.VpSourceId
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.fold
import orrery.game.score.VpSource
import orrery.game.score.isOver
import orrery.game.setup.isUnnamed

/** What points are summed under: a [VpSource] without the objective it names or the note written to it. */
sealed interface PointsKind {
    data object Objectives : PointsKind

    data object Custodians : PointsKind

    data object Imperial : PointsKind

    data class Named(val id: VpSourceId) : PointsKind

    data object Manual : PointsKind
}

/** How many finished games [key] sat in, and how many of them [key] won. */
data class Tally<K>(val key: K, val games: Int, val wins: Int)

/**
 * A game is finished while it has a winner: ended, and not reopened or undone since. Every other game is running.
 * All but [running] is about the finished ones.
 *
 * @property players by name as written, spaces around it aside, but for a seat nobody named; most wins first, then
 * fewest games, then by name
 * @property factions ordered like [players]; a seat without a faction is left out
 * @property averageRounds null without a finished game
 * @property points the sum of the live grants by where they came from, most first
 */
data class Statistics(
    val finished: Int,
    val running: Int,
    val players: List<Tally<String>>,
    val factions: List<Tally<FactionId>>,
    val averageRounds: Double?,
    val points: Map<PointsKind, Int>,
)

/** [damaged] are the games whose files could not be read to the end; [statistics] leaves them out. */
data class ArchiveStatistics(val statistics: Statistics, val damaged: List<GameId>)

/** A log without a game in it counts as neither finished nor running. */
fun statistics(catalog: Catalog, logs: List<GameLog>): Statistics =
    sum(logs.map { fold(catalog, it.liveActs) }.filter { it.setup.seats.isNotEmpty() })

/** [games] each have seats. */
private fun sum(games: List<GameState>): Statistics {
    val finished = games.filter { it.isOver() }
    return Statistics(
        finished = finished.size,
        running = games.size - finished.size,
        players = finished.tally({ it }) { seat -> seat.name.trim().takeUnless { seat.isUnnamed } },
        factions = finished.tally(FactionId::value) { it.faction },
        averageRounds = finished.map { it.round.number }.takeIf { it.isNotEmpty() }?.average(),
        points = finished.flatMap { it.score.grants }
            .groupingBy { it.source.kind() }
            .fold(0) { sum, grant -> sum + grant.points }
            .entries.sortedByDescending { it.value }
            .associate { it.toPair() },
    )
}

/**
 * The statistics of every game here, but for a version kept beside a shared game: that was one game at the table. A file that cannot be read, holds a line this app does not understand or has no
 * game in it is reported as damaged and hides no other. A torn last line is no damage, as in [GameFiles.load].
 * Reads every file, so it blocks for a while. A caller that has loaded the games gives them as [read], null for one
 * that cannot be read to its end, and no file is read again.
 */
fun GameFiles.statistics(catalog: Catalog, read: (GameId) -> GameState? = { whole(catalog, it) }): ArchiveStatistics {
    val games = mutableListOf<GameState>()
    val damaged = mutableListOf<GameId>()
    for (id in ids().filterNot { it.isOwnVersion }.sortedBy { it.value }) {
        val game = read(id)?.takeIf { it.setup.seats.isNotEmpty() }
        if (game == null) damaged += id else games += game
    }
    return ArchiveStatistics(sum(games), damaged)
}

private fun GameFiles.whole(catalog: Catalog, id: GameId): GameState? = try {
    val saved = load(id)
    if (saved.readOnly) null else fold(catalog, saved.log.liveActs)
} catch (_: Exception) { // Not only what reading throws: whatever it is, it is reported and hides no other.
    null
}

/** One game counts once for a key, however many of its seats share it. */
private fun <K : Any> List<GameState>.tally(name: (K) -> String, key: (Seat) -> K?): List<Tally<K>> {
    val games = flatMap { game -> game.setup.seats.mapNotNull(key).distinct() }.groupingBy { it }.eachCount()
    val wins = mapNotNull { game -> game.setup.seats.find { it.id == game.score.winner }?.let(key) }
        .groupingBy { it }.eachCount()
    return games.map { (who, played) -> Tally(who, played, wins[who] ?: 0) }
        .sortedWith(compareByDescending<Tally<K>> { it.wins }.thenBy { it.games }.thenBy { name(it.key) })
}

private fun VpSource.kind(): PointsKind = when (this) {
    is VpSource.Objective -> PointsKind.Objectives
    VpSource.Custodians -> PointsKind.Custodians
    VpSource.Imperial -> PointsKind.Imperial
    is VpSource.Named -> PointsKind.Named(id)
    is VpSource.Manual -> PointsKind.Manual
}
