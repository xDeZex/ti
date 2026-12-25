package orrery.app.ui.setup

import androidx.compose.runtime.saveable.Saver
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import orrery.app.DraftedTable
import orrery.catalog.Catalog
import orrery.catalog.DEFAULT_VP_TARGET
import orrery.catalog.Faction
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.catalog.RulesetConfig
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.event.GameEvent
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.afterMove
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.setup.factionOffers
import orrery.game.setup.movedTo
import orrery.game.setup.playable
import orrery.game.setup.randomFaction
import orrery.game.setup.randomFactions
import orrery.game.setup.recolored
import orrery.game.setup.sameGroup
import orrery.game.setup.withFaction

private fun List<Seat>.unnamed(): List<Seat> = map { it.copy(name = it.typedName()) }

/** The game being set up, as far as it has been entered. */
@Serializable
internal data class SetupDraft(
    val count: Int = 6,
    val config: RulesetConfig = RulesetConfig(false, false, vpTarget = DEFAULT_VP_TARGET, galacticEvents = emptySet()),
    /** All eight, so that a name survives a lower count chosen by mistake. The name is empty while none is typed. */
    val seats: List<Seat> = defaultSeats(SEAT_COUNTS.last).unnamed(),
    val speaker: SeatId = SeatId(0),
    /** "Pick from N": what was dealt to a seat that has not chosen yet. */
    val offers: Map<SeatId, List<FactionId>> = emptyMap(),
    /** Factions given up to the rules, each back with its box unless its seat holds another by then. */
    val shelved: Map<SeatId, FactionId> = emptyMap(),
    /** What the turn timer allows; null for a game without one. */
    val timer: TimerRules? = null,
    /** The form a finished draft pushed aside, kept until the user wants it back. */
    val replaced: SetupDraft? = null,
    /** Whether it was last time's group that pushed [replaced] aside, and not a draft. */
    val afterGroup: Boolean = false,
    /** The finished draft this form has taken, so that the same one does not fill it in again over later changes. */
    val took: String? = null,
    /** The form that "Start over" emptied, kept until a game starts. */
    val startedOver: SetupDraft? = null,
) {
    /** Whether anything is entered; what is kept aside does not count. */
    val entered: Boolean get() = form() != SetupDraft()

    private fun form(): SetupDraft = copy(replaced = null, afterGroup = false, took = null, startedOver = null)

    /** An empty form in its place, which holds on to this one, but to what was pushed aside only once. */
    fun startOver(): SetupDraft = SetupDraft(
        replaced = replaced,
        afterGroup = afterGroup,
        startedOver = copy(startedOver = null, replaced = null, afterGroup = false),
    )

    /** The form that [startOver] emptied; null where there is none. */
    fun undoStartOver(): SetupDraft? = startedOver?.copy(replaced = replaced, afterGroup = afterGroup)

    /** What of the form pushed aside is still wanted once a game has started: no table that was started over. */
    fun forNextTime(): SetupDraft = copy(startedOver = null, replaced = replaced?.forNextTime())

    /** The seats of the players at the table. */
    val table: List<Seat> get() = seats.take(count)

    /** [table] as the game gets it: a seat without a name has the default one of its place. */
    val players: List<Seat>
        get() = table.zip(defaultSeats(count)) { seat, unnamed ->
            seat.copy(name = seat.name.trim().ifEmpty { unnamed.name })
        }

    /** Who starts with the token; the first seat when the chosen one is not at the table. */
    val firstSpeaker: SeatId get() = speaker.takeIf { it.index < count } ?: SeatId(0)

    fun withTable(table: List<Seat>): SetupDraft = copy(seats = table + seats.drop(table.size))

    /**
     * The players of [group] in their places again, without factions, under [config] where it is known and with the
     * turn [timer] they had; where they had none, the one entered stays. Places beyond
     * them get the colours left. This form is kept in [replaced], unless nothing changes.
     */
    fun seating(group: List<Seat>, config: RulesetConfig?, timer: TimerRules?, catalog: Catalog): SetupDraft {
        val seated = sitting(group.sameGroup(), SeatId(0)).copy(timer = timer ?: this.timer)
        val again = config?.let { seated.playing(it, catalog) } ?: seated
        return if (again.form() == form()) this else again.copy(replaced = this, afterGroup = true)
    }

    /**
     * What a finished draft gave: its players, factions, speaker and boxes, with this form kept in [replaced]. What
     * the draft does not decide, points, events and time, stays. This form itself when it has taken this draft before,
     * whatever was changed since, or already is just that.
     */
    fun drafted(from: DraftedTable, catalog: Catalog): SetupDraft {
        val draft = from.toString()
        if (took == draft) return this
        val events = Ruleset(from.config, catalog).galacticEvents().map { it.id }.toSet()
        val boxes = from.config.copy(
            vpTarget = config.vpTarget,
            galacticEvents = config.galacticEvents intersect events,
        )
        val form = SetupDraft(timer = timer).sitting(from.seats, from.speaker).copy(config = boxes)
        if (form() == form) return copy(took = draft)
        return form.copy(replaced = if (entered) this else replaced, afterGroup = false, took = draft)
    }

    /** [again] in the first places; places beyond them get the colours left. */
    private fun sitting(again: List<Seat>, speaker: SeatId): SetupDraft {
        val colors = PlayerColor.entries - again.map { it.color }.toSet()
        val rest = defaultSeats(SEAT_COUNTS.last).unnamed().drop(again.size)
        return copy(
            count = again.size.coerceIn(SEAT_COUNTS),
            seats = again.unnamed() + rest.zip(colors) { seat, color -> seat.copy(color = color) } +
                rest.drop(colors.size),
            speaker = speaker,
            offers = emptyMap(),
            shelved = emptyMap(),
        )
    }

    fun renamed(seat: SeatId, name: String): SetupDraft =
        copy(seats = seats.map { if (it.id == seat) it.copy(name = name) else it })

    fun recolored(seat: SeatId, color: PlayerColor): SetupDraft = copy(seats = seats.recolored(seat, color))

    /** The player at the place [from] sits at [to] instead; the speaker, the factions and what was dealt go along. */
    fun moved(from: Int, to: Int): SetupDraft {
        fun SeatId.moved() = afterMove(SeatId(from), to, count)
        return withTable(table.movedTo(SeatId(from), to)).copy(
            speaker = firstSpeaker.moved(),
            offers = offers.mapKeys { it.key.moved() },
            shelved = shelved.mapKeys { if (it.key.index < count) it.key.moved() else it.key },
        )
    }

    /**
     * Under other rules. A faction they do not allow is shelved until they do, a faction they allow is never
     * touched, and a galactic event they do not have is given up.
     */
    fun playing(config: RulesetConfig, catalog: Catalog): SetupDraft {
        val ruleset = Ruleset(config, catalog)
        val events = ruleset.galacticEvents().map { it.id }.toSet()
        // What the seats hold comes first; then what was shelved returns where it still fits.
        val back = shelved.entries.sortedBy { it.key.index }
            .fold(seats.playable(ruleset)) { held, (seat, faction) ->
                val taken = held.mapNotNull { it.faction }.toSet()
                val fits = ruleset.factions(taken).any { it.id == faction }
                held.map { if (fits && it.id == seat && it.faction == null) it.copy(faction = faction) else it }
            }
        val given = seats.mapNotNull { seat -> seat.faction?.let { seat.id to it } }
        val without = back.filter { it.faction == null }.map { it.id }.toSet()
        return copy(
            config = config.copy(galacticEvents = config.galacticEvents intersect events),
            seats = back,
            offers = emptyMap(),
            shelved = (shelved + given).filterKeys { it in without },
        )
    }

    /** What [seat] may still take of what it was dealt: nothing once it has a faction. */
    fun offered(seat: Seat, ruleset: Ruleset): List<Faction> {
        if (seat.faction != null) return emptyList()
        val open = ruleset.factions(table.mapNotNull { it.faction }.toSet()).associateBy { it.id }
        return offers[seat.id].orEmpty().mapNotNull { open[it] }
    }

    /** What was dealt to the seat is kept, and is on offer again once it has no faction. */
    fun choose(seat: SeatId, faction: FactionId?, ruleset: Ruleset): SetupDraft =
        copy(seats = seats.withFaction(seat, faction, ruleset), shelved = shelved - seat)

    fun random(seat: SeatId, ruleset: Ruleset, random: Random): SetupDraft =
        dealt(table.randomFaction(seat, ruleset, random), ruleset).copy(shelved = shelved - seat)

    /** A random faction for every player without one. */
    fun randomRest(ruleset: Ruleset, random: Random): SetupDraft =
        dealt(table.randomFactions(ruleset, random), ruleset).copy(offers = emptyMap())

    fun offer(perSeat: Int, ruleset: Ruleset, random: Random): SetupDraft =
        copy(offers = table.factionOffers(perSeat, ruleset, random))

    /** The factions, and what is on offer or shelved, as they were in [before], everything else as it is. */
    fun factionsOf(before: SetupDraft): SetupDraft = copy(
        seats = seats.zip(before.seats) { seat, then -> seat.copy(faction = then.faction) },
        offers = before.offers,
        shelved = before.shelved,
    )

    /** The seats away from the table give up what [table] now holds. */
    private fun dealt(table: List<Seat>, ruleset: Ruleset): SetupDraft = withTable(table).let {
        it.copy(seats = it.seats.playable(ruleset))
    }

    fun create(): List<GameEvent> = createGame(players, config, firstSpeaker, timer)

    fun write(): String = json.encodeToString(this)

    companion object {
        val Saver = Saver<SetupDraft, String>({ it.write() }, { json.decodeFromString(it) })

        // What an older or newer app wrote is read as far as it goes.
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        /** The form that creates a game of this table, for one that is to be set up again. */
        fun of(seats: List<Seat>, speaker: SeatId, config: RulesetConfig, timer: TimerRules?): SetupDraft =
            SetupDraft(config = config, timer = timer).sitting(seats, speaker)

        /** What [write] wrote, fit for [catalog]; null when there is nothing, or nothing setup can show. */
        fun read(text: String?, catalog: Catalog): SetupDraft? {
            val draft = try {
                json.decodeFromString<SetupDraft>(text ?: return null)
            } catch (_: IllegalArgumentException) {
                // Not only bad JSON: the values check themselves too.
                return null
            }
            return draft.fit(catalog)
        }

        private fun SetupDraft.fit(catalog: Catalog): SetupDraft? {
            val whole = count in SEAT_COUNTS && seats.map { it.id.index } == (0 until SEAT_COUNTS.last).toList()
            if (!whole) return null
            // A faction this version does not have is given up. An older version wrote default names out as typed ones.
            return copy(
                seats = seats.unnamed().playable(Ruleset(config, catalog)),
                replaced = replaced?.fit(catalog),
                startedOver = startedOver?.fit(catalog),
            )
        }
    }
}
