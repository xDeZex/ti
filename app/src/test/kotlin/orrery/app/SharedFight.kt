package orrery.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import orrery.app.platform.TcpNetwork
import orrery.app.platform.secureRandom
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.courseJson
import orrery.app.ui.combat.rolling
import orrery.app.ui.combat.shared
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.combat.fight
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.sync.Reign
import orrery.testkit.BASE_GAME
import orrery.testkit.CATALOG
import orrery.testkit.Script

// A battle that is shared, on the screens of one device and without another: what the others do is done to its state.

/** Anna of L1Z1X attacks Ben of Sol. */
internal val AnnaOnBen = Matchup(
    attacker = Party(FactionId("l1z1x"), mapOf(UnitType.Dreadnought to 2, UnitType.Fighter to 3)),
    defender = Party(FactionId("sol"), mapOf(UnitType.Cruiser to 3, UnitType.Carrier to 1)),
)

internal fun gameOfFactions(): Script {
    val factions = listOf("l1z1x", "sol", "hacan", "jolnar", "letnev", "xxcha")
    val names = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn")
    val seats = defaultSeats(6).mapIndexed { index, seat ->
        seat.copy(name = names[index], faction = FactionId(factions[index]))
    }
    return Script(createGame(seats, BASE_GAME))
}

internal fun Course.roll() = act(now.rolling(now.step as FightStep.Roll))

/** The first battle whose rolls lead to such a state. */
internal fun Matchup.rolledUntil(wanted: (Fight) -> Boolean): Course = (0L..5_000L).firstNotNullOf { seed ->
    generateSequence(Course(checkNotNull(fight(CATALOG, seed)))) { it.takeIf { it.now.step is FightStep.Roll }?.roll() }
        .firstOrNull { wanted(it.now) }
}

internal fun Fight.waitsForHits(side: Side) = (step as? FightStep.TakeHits)?.side == side

private val means = SharingMeans(
    CoroutineScope(Job() + Dispatchers.Unconfined),
    Dispatchers.Unconfined,
    TcpNetwork(),
    ::secureRandom,
)

/** On [screen] of a game that is shared, in which [course] is fought. */
internal fun Device.startShared(course: Course, screen: Screen.InGame): AppState {
    val app = start(gameOfFactions(), screen, means = means)
    app.others(course)
    return app
}

/** Others lead the battle to [course], or put it away. */
internal fun AppState.others(course: Course?) {
    val battles = checkNotNull(combat.shared)
    battles.table = { BattleTable.Orders(Reign(1, "host"), side = null) }
    val game = checkNotNull(session.state.value).id
    battles.open(game)
    battles.play(course, seen = battles.of(game)?.course)
    check(combat.battle(game) === course)
}

/** What another device says to this one: the battle is now [course], or put away. */
internal fun AppState.elsewhere(course: Course?) {
    val battles = checkNotNull(combat.shared)
    val shown = checkNotNull(battles.of(session.state.value?.id))
    val text = course?.let { courseJson.encodeToString(checkNotNull(it.shared())) }
    val battle = SharedBattle(Stamp(Reign(0, ""), 0, "${shown.id}+"), BATTLE_VERSION, text)
    battles.told(from = 1, BattleWord(battle, shown.id).encode())
}

/** The device that orders the battle is out of reach. */
internal fun AppState.cutOff() {
    val battles = checkNotNull(combat.shared)
    battles.table = { BattleTable.Waits }
    battles.look()
}

/** The device that shares the game now has an app that shares no battles. */
internal fun AppState.olderHost() {
    val battles = checkNotNull(combat.shared)
    battles.table = { BattleTable.Orders(Reign(1, "host"), side = null, isBehind = true) }
    battles.look()
}

/** Others have begun a battle with an app that this one cannot follow. */
internal fun AppState.newerBattle() {
    val battles = checkNotNull(combat.shared)
    val after = checkNotNull(battles.of(session.state.value?.id)).id
    val battle = SharedBattle(Stamp(Reign(0, ""), 0, "newer"), BATTLE_VERSION + 1, "{}")
    battles.told(from = 1, BattleWord(battle, after).encode())
    check(combat.isUnreadable(session.state.value?.id))
}
