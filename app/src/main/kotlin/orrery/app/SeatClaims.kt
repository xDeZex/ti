package orrery.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import orrery.game.SeatId
import orrery.store.Membership
import orrery.store.Role
import orrery.sync.Reign

/**
 * Who plays where in the open game, and with whom its battle is shared. Both follow from [state], whatever led to that,
 * and go over the same connection; what comes of the battle is for [SharedBattles] to decide. Lives on the main thread.
 *
 * @param hosting the devices that are connected to this one, while it hosts
 * @param following the connection to a host, or an attempt at one
 * @param standing what this device is to the open game
 * @param keep writes down what it is from now on
 */
internal class SeatClaims(
    private val session: GameSession,
    means: SharingMeans?,
    private val combat: Combatants,
    private val state: StateFlow<SharingState>,
    private val hosting: () -> HostSide?,
    private val following: () -> GuestSide?,
    private val standing: () -> Standing?,
    private val keep: (Membership) -> Unit,
) {
    private val _claims = MutableStateFlow(Claims())
    val claims: StateFlow<Claims> = _claims.asStateFlow()

    /** The connection that this device's own claim was said over. */
    private var informed: Any? = null
    private var elsewhere = emptySet<SeatId>()

    init {
        means?.scope?.launch { state.collect { showClaims() } }
        combat.shared?.table = ::battleTable
    }

    fun claim(seats: Set<SeatId>) {
        if (state.value !is SharingState.Hosting && state.value !is SharingState.Following) return
        // Of a game that may be anybody's nothing can be written down.
        val open = standing()?.takeIf { it.member.role != Role.Unknown } ?: return
        keep(open.member.copy(claims = seats.sortedBy { it.index }))
        showClaims()
        sayClaims()
    }

    fun claimedElsewhere(seats: Set<SeatId>) {
        // First what goes with a new connection, which forgets what was heard over the last one.
        showClaims()
        elsewhere = seats
        showClaims()
    }

    private fun sayClaims() {
        hosting()?.claim(claims.value.mine)
        following()?.claim(claims.value.mine)
    }

    fun showClaims() {
        val now = state.value
        val joined = now is SharingState.Following && now.connected
        val side: Any? = hosting() ?: following().takeIf { joined }
        val isNew = side !== informed
        informed = side
        if (isNew) elsewhere = emptySet()
        val said = standing()?.member?.claims.takeIf { now is SharingState.Hosting || now is SharingState.Following }
        // A claim may come from another app, or from a file.
        val seats = session.state.value?.game?.setup?.seats.orEmpty().map { it.id }
        _claims.value = Claims(
            mine = seats.filter { it in said.orEmpty() }.toSet(),
            elsewhere = seats.filter { it in elsewhere }.toSet(),
            asked = said != null || !joined,
        )
        combat.shared?.look()
        if (isNew) {
            sayClaims()
            shareBattle()
        }
    }

    private fun battleTable(): BattleTable {
        val now = state.value
        val member = standing()?.member
        val follows = member?.role == Role.Follows || member?.role == Role.Unknown
        val reign = Reign(member?.term ?: 0, member?.host.orEmpty())
        return when {
            !follows -> BattleTable.Orders(reign, hosting(), isAlone = member?.role != Role.Hosts)

            // Each device has the battle to itself then, as before battles were shared.
            member.role == Role.Follows && !member.battles ->
                BattleTable.Orders(
                    reign,
                    side = null,
                    isAlone = true,
                    isBehind = (now as? SharingState.Following)?.connected == true,
                )

            now is SharingState.Following && now.connected -> following()?.let(BattleTable::Asks) ?: BattleTable.Waits

            else -> BattleTable.Waits
        }
    }

    /** There is another connection than before, or none. */
    private fun shareBattle() {
        val id = standing()?.id ?: return
        combat.shared?.open(id)
        combat.shared?.connected()
    }

    fun battleHeard(said: String) {
        // First what goes with a new connection, as for claims.
        showClaims()
        combat.shared?.heard(said)
    }
}

/** A host was not asked who plays on it: it was the shared table, and stays so without a question. */
internal fun Membership.claimsAsFollower() = claims ?: emptyList<SeatId>().takeIf { role == Role.Hosts }
