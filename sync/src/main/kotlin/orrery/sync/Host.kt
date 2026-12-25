package orrery.sync

import orrery.game.GameId
import orrery.game.SeatId

/** What the host has to do next, in this order. */
sealed interface HostStep {
    data class Send(val to: Int, val message: ToGuest) : HostStep

    /** Ends the connection once what was sent has gone out. */
    data class HangUp(val guest: Int) : HostStep

    /** Saves and shows [wish] if the game takes it, tells [Host.saved] of the line, and then [Host.answer]. */
    data class Save(val from: Int, val id: Int, val wish: Wish) : HostStep

    /** A device was turned away because its app speaks [protocol]. */
    data class Turned(val protocol: Int) : HostStep

    /**
     * Saves and shows [lines], which follow on what the game has, and tells [Host.saved] of them; or else
     * [Host.decline]s them, when this app cannot read them, or says that it [Host.failed].
     */
    data class Take(val from: Int, val lines: List<String>) : HostStep

    /**
     * Another device has taken over since, and was [at] these addresses. Only its own answer tells whether it hosts the
     * game still, so until then this one goes on.
     */
    data class Later(val at: List<String>) : HostStep

    /**
     * A device was turned away for now, which has the game as the host of the earlier [reign] had it, [at] these
     * addresses. Both have gone on since, so letting it in would replace what was played there. [Host.replace] does.
     */
    data class Parted(val reign: Reign, val at: List<String>) : HostStep

    /** The [seats] that joined devices have claimed. */
    data class Claimed(val seats: Set<SeatId>) : HostStep

    /** What a joined device says about the battle, and [Host.battle] is to be told of what becomes of it. */
    data class Battle(val from: Int, val said: String) : HostStep
}

/**
 * The device whose file is the game. It knows its guests by numbers the caller gives them, one per connection.
 *
 * @param lines the game's file
 * @param hash the same for the same lines on every device
 * @param addresses where this device can be reached, which every guest is told
 * @param battles whether this app shares the battle too, which every guest is told
 * @param common how many of the [lines] are from before this device took over; 0 where it always was the host
 * @param commonWith the host whose game those are, as its [Reign] names it; empty when that is not known
 */
class Host(
    private val game: GameId,
    private val reign: Reign,
    lines: List<String>,
    private val hash: (List<String>) -> String,
    private var addresses: List<String> = emptyList(),
    private val battles: Boolean = false,
    common: Int = 0,
    private val commonWith: String = "",
) {
    private val lines = lines.toMutableList()

    /** As many of the lines as [commonWith] may have too, as nothing was done here on its own until then. */
    var common = common
        private set

    /** Whatever was played under these gives way to this game. */
    private val replaced = mutableSetOf<Reign>()
    private val guests = mutableSetOf<Int>()

    /** Those that came with the game of [commonWith]. */
    private val ofBefore = mutableSetOf<Int>()

    /** What a guest has beyond the first [start] lines, [of] in all, as far as it [arrived]. */
    private class Offer(val start: Int, val of: Int) {
        val arrived = mutableListOf<String>()
        var size = 0L
    }

    private val offers = mutableMapOf<Int, Offer>()

    /** Who plays on this device, and on each joined one that has said so. */
    private var mine = emptySet<SeatId>()
    private val claims = mutableMapOf<Int, Set<SeatId>>()

    /** What every device is told about the battle; null before there is anything to say. */
    private var battle: String? = null

    /** What the game takes up on its way to a guest, in bytes, which are at least as many as its characters. */
    var size = lines.sumOf(::lineSize)
        private set

    /** How many devices have joined. */
    val count: Int get() = guests.size

    fun knows(guest: Int): Boolean = guest in guests

    /** [message] is null when it could not be read; [now] is the host's time. */
    fun receive(from: Int, message: ToHost?, now: Long): List<HostStep> = when {
        message is Hello && from !in guests -> greet(from, message)
        message == null || message is Hello || from !in guests -> part(from, Parting.Unreadable)
        message is Propose -> consider(from, message)
        message is Rest -> offered(from, message)
        message is AskTime -> listOf(HostStep.Send(from, Time(message.sent, now)))
        message is Topic && message.name == CLAIMS -> message.claims()?.let { claimed(from, it) } ?: emptyList()
        message is Topic && message.name == BATTLE -> listOf(HostStep.Battle(from, message.body))
        else -> emptyList() // A topic this app does not know.
    }

    private fun greet(guest: Int, hello: Hello): List<HostStep> {
        if (hello.protocol != PROTOCOL) return part(guest, Parting.Protocol) + HostStep.Turned(hello.protocol)
        val copy = hello.copy?.takeIf { it.game == game }
        val known = hello.reign?.takeIf { copy != null }
        if (known?.sound == false) return part(guest, Parting.Unreadable)
        if (known != null && known > reign) {
            return part(guest, Parting.Outdated) + HostStep.Later(hello.at.addresses())
        }
        val apart = copy != null && !(copy.lines in 1..lines.size && hash(lines.take(copy.lines)) == copy.hash)
        if (apart && known != null && known < reign && known !in replaced && isPlayedOn(copy, known)) {
            return part(guest, Parting.Closed) + HostStep.Parted(known, hello.at.addresses())
        }
        guests += guest
        if (known?.host == commonWith) ofBefore += guest
        val can = if (battles) listOf(BATTLE) else emptyList()
        return listOf(HostStep.Send(guest, Welcome(game, lines.size, reign, can, apart))) +
            lines.inMessages(if (copy == null || apart) 0 else copy.lines, ::Lines).map { HostStep.Send(guest, it) } +
            whereabouts(guest) +
            listOfNotNull(claimsFor(guest).takeIf { it.isNotEmpty() }?.let { HostStep.Send(guest, claimsTopic(it)) }) +
            battleFor(guest)
    }

    /**
     * Not where this device has only not heard yet of what the [copy] has beyond the game here: that is still to come.
     * What a longer one begins with cannot be seen from here. It is sure only where all there is here is the game of
     * the very host that the copy is of; in any other case somebody is asked, though it may be needless.
     */
    private fun isPlayedOn(copy: Copy, known: Reign) =
        copy.lines <= lines.size || lines.size > common || known.host != commonWith

    /** Lets in who has the game as it was played on under [earlier]. It keeps that beside this one. */
    fun replace(earlier: Reign) {
        replaced += earlier
    }

    /** How the battle stands from now on: [said] to all, and to whoever joins later. */
    fun battle(said: String): List<HostStep> {
        battle = said
        return guests.flatMap(::battleFor)
    }

    /** Says again how it stands, to a [guest] whose own word came to nothing. */
    fun battleFor(guest: Int): List<HostStep> =
        listOfNotNull(battle?.takeIf { guest in guests }?.let { HostStep.Send(guest, Topic(BATTLE, it)) })

    /** The seats that some other device than that of [guest] has claimed. */
    private fun claimsFor(guest: Int): Set<SeatId> = mine + (claims - guest).values.flatten()

    /** The players of [seats] play on this device. */
    fun claim(seats: Set<SeatId>): List<HostStep> {
        if (seats == mine) return emptyList()
        mine = seats
        return guests.map { HostStep.Send(it, claimsTopic(claimsFor(it))) }
    }

    private fun claimed(guest: Int, seats: Set<SeatId>): List<HostStep> {
        if (seats == claims[guest].orEmpty()) return emptyList()
        claims[guest] = seats
        return (guests - guest).map { HostStep.Send(it, claimsTopic(claimsFor(it))) } +
            HostStep.Claimed(claims.values.flatten().toSet())
    }

    private fun whereabouts(guest: Int) =
        if (addresses.isEmpty()) emptyList() else listOf(HostStep.Send(guest, addressTopic(addresses)))

    /** This device can be reached at other [addresses] now. */
    fun moved(addresses: List<String>): List<HostStep> {
        this.addresses = addresses
        return guests.flatMap(::whereabouts)
    }

    /**
     * Whatever was saved here while these were on their way has gone to that device too, which sees for itself what became
     * of its lines. So there is something to do only if they still follow on all there is.
     */
    private fun offered(guest: Int, rest: Rest): List<HostStep> {
        val offer = offers.getOrPut(guest) { Offer(rest.from, rest.of) }
        val sound = offer.start in 1..lines.size &&
            rest.of == offer.of &&
            rest.of <= MOST_LINES &&
            rest.from == offer.start + offer.arrived.size &&
            rest.from + rest.lines.size <= rest.of &&
            rest.lines.areLines()
        offer.arrived += rest.lines
        offer.size += rest.lines.sumOf(::lineSize)
        if (!sound || offer.size > MOST_CHARACTERS) return part(guest, Parting.Unreadable)
        // All guests together may hold one game's worth. One over it keeps its version, and may bring it again.
        if (offers.values.sumOf { it.size } > MOST_CHARACTERS) return part(guest, Parting.NotSaved)
        if (offer.start + offer.arrived.size < offer.of) return emptyList()
        offers -= guest
        val whole = lines.take(offer.start) + offer.arrived
        val news = whole.drop(lines.size)
        return when {
            news.isEmpty() || whole.take(lines.size) != lines -> emptyList()
            takes(news) -> listOf(HostStep.Take(guest, news))
            else -> decline(guest)
        }
    }

    /** This app cannot read what [guest] has beyond its own. */
    fun decline(guest: Int): List<HostStep> =
        if (guest in guests) listOf(HostStep.Send(guest, Declined)) else emptyList()

    /** What [guest] has beyond the game here could not be saved. It keeps that, and may try again. */
    fun failed(guest: Int): List<HostStep> = if (guest in guests) part(guest, Parting.NotSaved) else emptyList()

    private fun consider(guest: Int, proposal: Propose): List<HostStep> = when {
        proposal.base !in 1..lines.size -> part(guest, Parting.Unreadable)
        proposal.wish == Unreadable -> answer(guest, proposal.id, Refusal.Unreadable)
        proposal.base < lines.size -> answer(guest, proposal.id, Refusal.Stale)
        full() -> answer(guest, proposal.id, Refusal.NotSaved)
        else -> listOf(HostStep.Save(guest, proposal.id, proposal.wish))
    }

    /** What a proposal's line will be is not known yet, only that it is no longer than any line may be. */
    private fun full() = lines.size >= MOST_LINES || size + MAX_LINE > MOST_CHARACTERS

    /** Whether the game can still be shared with [more] added. */
    fun takes(more: List<String>): Boolean {
        val sizes = more.map(::lineSize)
        return sizes.all { it <= MAX_LINE } &&
            lines.size + more.size <= MOST_LINES &&
            size + sizes.sum() <= MOST_CHARACTERS
    }

    /** [more] is in the host's file and on its screen, whoever asked for it or had it. */
    fun saved(more: List<String>): List<HostStep> {
        val before = lines.size
        lines += more
        size += more.sumOf(::lineSize)
        val news = lines.inMessages(before, ::Lines)
        return guests.flatMap { guest -> news.map { HostStep.Send(guest, it) } }
    }

    /** [more] is what [guest] had beyond this device, and is saved here now. */
    fun taken(guest: Int, more: List<String>): List<HostStep> {
        if (common == lines.size && guest in ofBefore) common += more.size
        return saved(more)
    }

    fun answer(guest: Int, id: Int, refusal: Refusal?): List<HostStep> =
        if (guest in guests) listOf(HostStep.Send(guest, Answer(id, refusal))) else emptyList()

    /** The connection has ended, and nobody plays there any more until the device says so again. */
    fun gone(guest: Int): List<HostStep> {
        guests -= guest
        ofBefore -= guest
        offers -= guest
        return claimed(guest, emptySet()).also { claims -= guest }
    }

    /**
     * Sharing ends for all, and with it who plays where; or it goes on elsewhere, at the addresses last [moved] to, when
     * it is [outdated]. With [newCode] the guests are told first that it goes on here, under another code.
     */
    fun stop(outdated: Boolean = false, newCode: Boolean = false): List<HostStep> {
        claims.clear()
        val word = Topic(NEW_CODE, "")
        return guests.toList().flatMap {
            val told = if (newCode) listOf(HostStep.Send(it, word)) else emptyList()
            told + part(it, if (outdated) Parting.Outdated else Parting.Closed)
        }
    }

    private fun part(guest: Int, why: Parting): List<HostStep> {
        guests -= guest
        ofBefore -= guest
        offers -= guest
        return listOf(HostStep.Send(guest, Bye(why)), HostStep.HangUp(guest))
    }
}
