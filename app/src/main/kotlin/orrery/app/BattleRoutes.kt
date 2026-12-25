package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import orrery.app.ui.combat.CombatFace
import orrery.app.ui.combat.CombatScreen
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.FightScreen
import orrery.app.ui.combat.rememberAtTable
import orrery.app.ui.combat.untouchedSides
import orrery.app.ui.design.LocalMine
import orrery.combat.Matchup
import orrery.combat.fight

/**
 * The sides of a fight, with the way to the battle on [fight] or, on the [face] of the odds, with what is likely. In a
 * game its [session] is given, and its frame has the way back; outside one, [onBack] is.
 */
@Composable
internal fun Odds(
    app: AppState,
    fight: Screen,
    onBack: (() -> Unit)? = null,
    session: SessionState? = null,
    face: CombatFace = CombatFace.Battle,
) {
    val navigator = app.navigator
    // The odds are left for what is gone to from them, so that back never brings them up unasked.
    val leaveOdds = { if (face == CombatFace.Odds) navigator.back() }
    val toFight = {
        leaveOdds()
        if (navigator.current != fight) navigator.openOrReturn(fight)
    }
    val combat = app.combat
    val untouched = session?.game?.untouchedSides(LocalMine.current) ?: Matchup()
    val matchup = combat.matchup(session?.id, untouched, session?.game)
    val battle = combat.battle(session?.id)
    // Others play on while these sides lie over the battle.
    SideEffect { combat.placement.follow(battle) }
    // With the galactic events and laws of the game in the cards.
    val catalog = app.catalog.rememberAtTable(session?.game)
    // Another planet is entered from the top, wherever the sides before it were left.
    key(combat.invasion(session?.id)) {
        CombatScreen(
            catalog = catalog,
            matchup = matchup,
            onChange = { combat.choose(session?.id, it, session?.game) },
            onBack = onBack,
            game = session?.game,
            battle = battle,
            elsewhere = combat.isElsewhere(session?.id),
            unreadable = combat.isUnreadable(session?.id),
            live = combat.takesActs(session?.id),
            note = combat.note(session?.id),
            lastBattle = combat.setAside(session?.id),
            lost = combat.isLost(session?.id),
            onLostSeen = combat::seenLost,
            face = face,
            onFace = {
                if (it == CombatFace.Odds) {
                    navigator.open(oddsOf(session))
                } else {
                    leaveOdds()
                    val sides = combatOf(session)
                    if (navigator.current != fight && navigator.current != sides) navigator.open(sides)
                }
            },
            onBringBack = { if (combat.bringBack(session?.id)) toFight() },
            onBattle = toFight,
            onFight = {
                val begun = matchup.fight(catalog, app.random.nextLong())?.let(::Course)
                // They may have followed the game since they were entered: Done knows them by what was fought with.
                if (begun != null) combat.choose(session?.id, matchup, session?.game)
                if (begun != null && combat.begin(session?.id, begun, battle)) toFight()
            },
        )
    }
}

private fun combatOf(session: SessionState?) = if (session == null) Screen.Battle else Screen.Combat

private fun oddsOf(session: SessionState?) = if (session == null) Screen.HomeOdds else Screen.Odds

private const val GONE = "The shared game has no battle any more."
private const val ANOTHER = "Another device has begun a new battle."

/** The battle. A start on its screen that finds none it can read leads back to the sides. */
@Composable
internal fun Battle(app: AppState, onBack: (() -> Unit)? = null, session: SessionState? = null) {
    val current = app.combat.battle(session?.id)
    val isOwnAct = app.combat.isOwnAct(session?.id)
    // Where others have put it away or begun another, whoever still looks at how it ended leaves when they want to.
    var ended by remember { mutableStateOf<Course?>(null) }
    val read = ended?.takeIf { current == null || !(isOwnAct || current.isSameFight(it)) }
    LaunchedEffect(current) { if (read == null) ended = current?.takeIf { it.now.step == null } }
    val battle = read ?: current
    var wasThere by remember { mutableStateOf(false) }
    if (battle == null) {
        LaunchedEffect(Unit) {
            if (wasThere && !isOwnAct && !app.combat.isUnreadable(session?.id)) app.session.tell(GONE)
            app.navigator.back()
        }
        return
    }
    LaunchedEffect(Unit) { wasThere = true }
    // Out of reach there is nothing to put away, only to leave.
    val finish = {
        if (app.combat.takesActs(session?.id)) {
            if (read == null) app.combat.done(session?.id, seen = current) else app.combat.leave(session?.id, read)
        }
        app.navigator.back()
    }
    FightScreen(
        catalog = app.catalog.rememberAtTable(session?.game),
        course = battle,
        onCourse = { app.combat.play(session?.id, it, seen = battle) },
        onCard = { app.combat.play(session?.id, it, seen = battle) },
        seed = app.random::nextLong,
        onDone = finish,
        invasion = app.combat.invasion(session?.id),
        onInvade = { planet ->
            finish()
            // After Done, which leaves clean sides behind.
            app.combat.invade(session?.id, planet, session?.game)
            val sides = combatOf(session)
            if (app.navigator.current != sides) app.navigator.open(sides)
        },
        onBack = onBack,
        placement = app.combat.placement,
        // Over the battle, so that back returns to it.
        onOdds = { app.navigator.open(oddsOf(session)) },
        game = session?.game,
        live = read == null && app.combat.takesActs(session?.id),
        note = when {
            read == null || isOwnAct -> app.combat.note(session?.id)
            current == null -> GONE
            else -> ANOTHER
        },
    )
}
