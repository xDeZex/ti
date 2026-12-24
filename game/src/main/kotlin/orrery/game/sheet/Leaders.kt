package orrery.game.sheet

import orrery.catalog.Leader
import orrery.game.SeatId
import orrery.game.event.GameEvent
import orrery.game.event.LeaderSet
import orrery.game.log.GameState
import orrery.game.setup.isPlaying

enum class LeaderKind { Agent, Commander, Hero }

/** One leader of a seat as it stands. */
data class SeatLeader(val leader: Leader, val kind: LeaderKind, val status: LeaderStatus) {
    /** Where the usual next tap takes it. */
    val next: LeaderStatus
        get() = when (kind) {
            LeaderKind.Agent ->
                if (status == LeaderStatus.Ready) LeaderStatus.Exhausted else LeaderStatus.Ready

            LeaderKind.Commander ->
                if (status == LeaderStatus.Ready) LeaderStatus.Locked else LeaderStatus.Ready

            LeaderKind.Hero -> when (status) {
                LeaderStatus.Locked -> LeaderStatus.Ready
                LeaderStatus.Purged -> LeaderStatus.Ready
                LeaderStatus.Ready, LeaderStatus.Exhausted -> LeaderStatus.Purged
            }
        }

    /** The way back where [next] leads onwards: an unlocked hero can be locked again. */
    val back: LeaderStatus?
        get() = LeaderStatus.Locked.takeIf { kind == LeaderKind.Hero && status == LeaderStatus.Ready }
}

/** The seat's leaders; none in a game without leaders, or while no faction is chosen. */
fun GameState.leadersOf(seat: SeatId): List<SeatLeader> {
    if (!setup.ruleset.hasLeaders) return emptyList()
    val faction = faction(seat) ?: return emptyList()
    val leaders = faction.leaders
    val set = sheet(seat).leaders
    fun entry(leader: Leader, kind: LeaderKind): SeatLeader {
        val unlocked = kind == LeaderKind.Agent ||
            (kind == LeaderKind.Commander && setup.ruleset.startsWithCommander(faction.id))
        val start = if (unlocked) LeaderStatus.Ready else LeaderStatus.Locked
        return SeatLeader(leader, kind, set[leader.id] ?: start)
    }
    return (listOf(leaders.agent) + leaders.additionalAgents).map { entry(it, LeaderKind.Agent) } +
        entry(leaders.commander, LeaderKind.Commander) +
        entry(leaders.hero, LeaderKind.Hero)
}

/** Nothing when the seat has no such leader or it stands there already. */
fun GameState.setLeader(seat: SeatId, leader: String, status: LeaderStatus): List<GameEvent> {
    val now = leadersOf(seat).find { it.leader.id == leader } ?: return emptyList()
    return if (now.status == status || !isPlaying(seat)) emptyList() else listOf(LeaderSet(seat, leader, status))
}

/** The leader's name, or the id of one this seat's faction does not have. */
fun GameState.leaderName(seat: SeatId, leader: String): String =
    leadersOf(seat).find { it.leader.id == leader }?.leader?.name ?: leader
