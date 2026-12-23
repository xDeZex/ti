package orrery.galaxy

import kotlin.random.Random
import kotlinx.serialization.Serializable

const val PLAYERS = 6

/** What a draft is dealt from. The same settings give the same draft. */
@Serializable
data class DraftSettings(
    val seed: Long,
    val boxes: Boxes = Boxes(),
    val names: List<String> = emptyList(),
    val poolSize: Int = 9,
    val bans: Set<String> = emptySet(),
) {
    /** The name of player [player], counted from 0. */
    fun name(player: Int): String = names.getOrNull(player)?.ifBlank { null } ?: "Player ${player + 1}"
}

/** One thing a player takes on their turn. A player takes one of each kind. */
@Serializable
sealed interface Pick

/** A faction and, for one that borrows its home, [home]: the id of the lender it plays on the home of. */
@Serializable
data class FactionPick(val id: String, val home: String? = null) : Pick

@Serializable
data class SlicePick(val index: Int) : Pick

/** A place at the table, 1 to 6 clockwise; 1 is the speaker. */
@Serializable
data class PositionPick(val position: Int) : Pick

/** What a player has so far. */
data class Hand(val faction: Faction? = null, val slice: Int? = null, val position: Int? = null)

/**
 * A draft in progress. [pool] is the factions on offer, [order] the players as they pick in the first
 * round; the second round runs backwards, the third forwards again.
 */
data class Draft(
    val settings: DraftSettings,
    val slices: List<Slice>,
    val pool: List<Faction>,
    val order: List<Int>,
    private val lenders: List<Faction>,
    val picks: List<Pick> = emptyList(),
) {
    val complete: Boolean get() = picks.size == PICKS

    /** The player whose turn it is, or null when the draft is over. */
    val turn: Int? get() = if (complete) null else playerAt(picks.size)

    /** 1 to 3 while the draft runs. */
    val round: Int get() = picks.size / PLAYERS + 1

    private fun playerAt(pick: Int): Int {
        val inRound = pick % PLAYERS
        return order[if (pick / PLAYERS % 2 == 0) inRound else PLAYERS - 1 - inRound]
    }

    fun hand(player: Int): Hand = picks.filterIndexed { index, _ -> playerAt(index) == player }
        .fold(Hand()) { hand, pick ->
            when (pick) {
                is FactionPick -> hand.copy(faction = pool.first { it.id == pick.id })
                is SlicePick -> hand.copy(slice = pick.index)
                is PositionPick -> hand.copy(position = pick.position)
            }
        }

    /** The player who took [pick], or null while it is free. A faction is taken whichever home it got. */
    fun takenBy(pick: Pick): Int? = picks
        .indexOfFirst { if (pick is FactionPick) it is FactionPick && it.id == pick.id else it == pick }
        .takeIf { it >= 0 }?.let(::playerAt)

    /** Whether the player whose turn it is may take [pick]. */
    fun allows(pick: Pick): Boolean {
        val hand = hand(turn ?: return false)
        if (takenBy(pick) != null) return false
        return when (pick) {
            is FactionPick -> hand.faction == null && allowsFaction(pick)
            is SlicePick -> hand.slice == null && pick.index in slices.indices
            is PositionPick -> hand.position == null && pick.position in 1..PLAYERS
        }
    }

    /** The draft after [pick], or unchanged if it is not allowed. */
    fun pick(pick: Pick): Draft = if (allows(pick)) copy(picks = picks + pick) else this

    fun undo(): Draft = copy(picks = picks.dropLast(1))

    /**
     * The faction whose home [faction] plays on: its own, or for one that borrows, the one chosen when it
     * was picked. Null for a borrower nobody has picked.
     */
    fun homeOf(faction: Faction): Faction? {
        if (faction.homeTile != null) return faction
        val chosen = factionPicks().find { it.id == faction.id }?.home
        return lenders.find { it.id == chosen }
    }

    /** The factions [faction] can borrow a home from with these boxes, taken or not; none if it has its own. */
    fun lendersOf(faction: Faction): List<Faction> =
        faction.borrowsFrom.mapNotNull { id -> lenders.find { it.id == id } }

    private fun factionPicks(): List<FactionPick> = picks.filterIsInstance<FactionPick>()

    /** Whether the faction's home is free and enough factions stay open for the players still without one. */
    private fun allowsFaction(pick: FactionPick): Boolean {
        val faction = pool.find { it.id == pick.id } ?: return false
        // A home is used up by its own faction and by the borrower that chose it.
        val used = factionPicks().flatMap { listOfNotNull(it.id, it.home) }.toSet()
        val homeFree = if (faction.homeTile != null) {
            pick.home == null && faction.id !in used
        } else {
            pick.home !in used && lendersOf(faction).any { it.id == pick.home }
        }
        val after = used + listOfNotNull(pick.id, pick.home)
        val open = pool.count { left ->
            left.id !in after && (left.homeTile != null || lendersOf(left).any { it.id !in after })
        }
        return homeFree && open >= PLAYERS - factionPicks().size - 1
    }

    private companion object {
        const val PICKS = PLAYERS * 3
    }
}

/** The factions the boxes hold, banned ones included. */
fun Atlas.factionsIn(boxes: Boxes): List<Faction> {
    val ruleset = boxes.ruleset(catalog)
    return factions.filter { ruleset.has(it.box) }.sortedBy { it.sortName }
}

/** Deals a new draft, or null when the bans leave fewer factions than players. */
fun Atlas.draft(settings: DraftSettings): Draft? {
    val random = Random(settings.seed)
    val slices = slices(settings.boxes, random)
    val order = (0 until PLAYERS).shuffled(random)
    val inBoxes = factionsIn(settings.boxes)
    val offered = inBoxes.filter { it.id !in settings.bans }.shuffled(random)
    val size = settings.poolSize.coerceAtLeast(PLAYERS)
    var pool = offered.take(size)

    // With only as many factions as players every one is picked, so a borrower needs a home outside them.
    if (pool.size == PLAYERS) {
        val ids = pool.map { it.id }.toSet()
        val homeless = pool.filter { it.homeTile == null && ids.containsAll(it.borrowsFrom.available(inBoxes)) }
        pool = (pool - homeless.toSet()) + offered.drop(PLAYERS).take(homeless.size)
    }
    return if (pool.size < PLAYERS) null else Draft(settings, slices, pool.sortedBy { it.sortName }, order, inBoxes)
}

private fun List<String>.available(factions: List<Faction>): List<String> =
    filter { id -> factions.any { it.id == id } }
