package orrery.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import orrery.app.platform.rememberImageShare
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.agenda.HalfVote
import orrery.app.ui.agenda.LawsScreen
import orrery.app.ui.agenda.LocalHalfVote
import orrery.app.ui.archive.ArchiveScreen
import orrery.app.ui.combat.BattleWay
import orrery.app.ui.combat.CombatFace
import orrery.app.ui.combat.CombatScreen
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.FightScreen
import orrery.app.ui.combat.keptAfterKill
import orrery.app.ui.combat.rememberAtTable
import orrery.app.ui.combat.sidesOf
import orrery.app.ui.combat.untouchedSides
import orrery.app.ui.design.LocalMine
import orrery.app.ui.design.LocalTheirs
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Remedy
import orrery.app.ui.design.TimerStrip
import orrery.app.ui.design.countdown
import orrery.app.ui.design.rememberTimer
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.galaxy.GalaxyScreen
import orrery.app.ui.home.HomeScreen
import orrery.app.ui.home.SharedGame
import orrery.app.ui.now.NowScreen
import orrery.app.ui.players.PlayersScreen
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.score.EndGamePrompt
import orrery.app.ui.score.ObjectiveBoard
import orrery.app.ui.score.RevealPicker
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SeatsScreen
import orrery.app.ui.setup.SetupDraft
import orrery.app.ui.setup.SetupScreen
import orrery.app.ui.share.DeleteHostedPrompt
import orrery.app.ui.share.DevicesScreen
import orrery.app.ui.share.InvitationPrompt
import orrery.app.ui.share.JoinPrompt
import orrery.app.ui.share.JoinScreen
import orrery.app.ui.share.PartedPrompt
import orrery.app.ui.share.SeatsElsewhere
import orrery.app.ui.share.SeatsPrompt
import orrery.app.ui.share.StopHostingPrompt
import orrery.app.ui.share.TAKE_OVER
import orrery.app.ui.share.TakeOverPrompt
import orrery.app.ui.share.hostsNearby
import orrery.app.ui.table.AwayPrompt
import orrery.app.ui.table.TableScreen
import orrery.app.ui.timeline.TimelineScreen
import orrery.app.ui.timer.TimerScreen
import orrery.app.ui.tools.Tool
import orrery.app.ui.tools.ToolGroup
import orrery.app.ui.tools.ToolsScreen
import orrery.app.update.UpdateState
import orrery.catalog.reference.EntryKey
import orrery.catalog.reference.EntryKind
import orrery.combat.Matchup
import orrery.combat.fight
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.agenda.laws
import orrery.game.clock.lastTimerRules
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
import orrery.game.event.TimerSet
import orrery.game.frontier.expedition
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.seatsInOrder
import orrery.game.score.isOver
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying
import orrery.sync.Invitation

/** How soon a network that has come or gone is seen where this device's addresses are shown. */
private val LOOK_AGAIN = 3.seconds

/** The whole app below the theme, and the only place where features meet. */
@Composable
fun OrreryApp(
    appName: String,
    versionName: String,
    app: AppState,
    update: UpdateState,
    io: CoroutineDispatcher,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    sharing: SharingActs = app.sharing,
    nearby: Nearby = app.nearby,
) {
    val navigator = app.navigator
    // Before the battle screen, which starts from them.
    keptAfterKill(app.combat.placement)
    val session by app.session.state.collectAsState()
    // What a finished draft fills into setup; the galaxy is kept meanwhile, so back returns to the draft.
    var drafted by remember { mutableStateOf<DraftedTable?>(null) }
    val galaxy = rememberSaveableStateHolder()
    val halfVote = HalfVote.remember(session?.id)
    // Which of its two views the galaxy opens on.
    var draftFirst by rememberSaveable { mutableStateOf(false) }
    // What the draft asked for from setup takes over from its form.
    var draftSeed by remember { mutableStateOf<DraftSeed?>(null) }
    // An invitation that is being joined, until the join screen holds it.
    var scanned by remember { mutableStateOf<Invitation?>(null) }
    BackHandler(enabled = navigator.canGoBack, onBack = navigator::back)
    val shared by sharing.state.collectAsState()
    // Outlives the game's screens: what deletes their game must not end with them.
    val scope = rememberCoroutineScope()
    val signaller = remember(app, sharing) { TimerSignaller(app, sharing.claims) }
    TickOnCall(app.calls, signaller::takesOver)

    // What would end the sharing of the open game, until somebody has said so.
    var instead by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun unlessHosting(open: () -> Unit) = if (shared.shares) instead = open else open()
    var deleting by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun openGame(id: GameId) = if (id == session?.id) app.openGame(id) else unlessHosting { app.openGame(id) }

    fun openGalaxy(seed: DraftSeed? = null) {
        galaxy.removeState("galaxy")
        draftFirst = seed != null
        draftSeed = seed
        navigator.open(Screen.Galaxy)
    }

    // Android closes the app when it has installed the update, so no game can be opened until then.
    when (val screen = if (update is UpdateState.Installing) Screen.About else navigator.current) {
        Screen.Home -> {
            val games by produceState<List<GameEntry>?>(null, app.unopened) {
                value = withContext(io) { app.savedGames() }
            }
            HomeScreen(
                appName = appName,
                versionName = versionName,
                games = games,
                newVersion = update.release?.versionName,
                onNewGame = {
                    drafted = null
                    navigator.open(Screen.Setup)
                },
                onOpen = ::openGame,
                onJoin = { navigator.open(Screen.Join) },
                onArchive = { navigator.open(Screen.Archive) },
                onGalaxy = { openGalaxy() },
                onCombat = { navigator.open(Screen.Battle) },
                onReference = { navigator.open(Screen.Library) },
                onAbout = { navigator.open(Screen.About) },
                afterCrash = app.afterCrash,
                shared = session?.let { open -> shared.inWords()?.let { SharedGame(open.id, it) } },
                // Of the open game, so back leads here again.
                onDevices = { navigator.open(Screen.Devices) },
            )
        }

        Screen.About -> AboutScreen(
            appName = appName,
            versionName = versionName,
            update = update,
            sharing = shared,
            onCheck = onCheck,
            onUpdate = onUpdate,
            onBack = navigator::back,
            battleUnderWay = app.combat.isUnderWay,
        )

        Screen.Setup -> SetupScreen(
            catalog = app.catalog,
            lastGroup = app.lastGroup,
            onStart = app::startGame,
            onBack = navigator::back,
            random = app.random,
            saved = app.setupDraft,
            onDraft = app::keepSetupDraft,
            drafted = drafted,
            onDrafted = { drafted = null },
            lastConfig = app.lastConfig,
            lastTimer = app.lastTimer,
            onDraftFirst = {
                drafted = null
                openGalaxy(it)
            },
            beforeStart = ::unlessHosting,
        )

        Screen.Archive -> ArchiveRoute(
            app,
            io,
            beforeDelete = { id, delete ->
                if (shared.shares && id == session?.id) deleting = delete else delete()
            },
        ) { archive ->
            ArchiveScreen(archive, app.catalog, onOpen = ::openGame, onBack = navigator::back)
        }

        Screen.Galaxy -> galaxy.SaveableStateProvider("galaxy") {
            GalaxyScreen(
                catalog = app.catalog,
                onBack = navigator::back,
                saved = app.galaxyDraft,
                onDraft = app::keepGalaxyDraft,
                onStartGame = {
                    drafted = it
                    navigator.open(Screen.Setup)
                },
                draftFirst = draftFirst,
                seed = draftSeed,
            )
        }

        Screen.Battle -> Odds(app, Screen.Skirmish, onBack = navigator::back)

        Screen.HomeOdds -> Odds(app, Screen.Skirmish, onBack = navigator::back, face = CombatFace.Odds)

        Screen.Skirmish -> Battle(app, onBack = navigator::back)

        Screen.Library -> ReferenceScreen(app.catalog, onBack = navigator::back)

        Screen.Join -> {
            // Whoever goes back does not want the game to open later. One that is there already is not left by this.
            fun cancel() {
                if (shared.joining) sharing.cancelJoin()
                navigator.back()
            }
            BackHandler(onBack = ::cancel)
            var typed by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
            JoinScreen(
                shared,
                onJoin = { addresses, code ->
                    val ends = shared.shares || (shared as? SharingState.Following)?.connected == true
                    if (ends) typed = addresses to code else sharing.join(addresses, code)
                },
                onBack = ::cancel,
                hosts = hostsNearby(nearby),
                invitation = scanned,
                taken = { scanned = null },
            )
            typed?.let { (addresses, code) ->
                JoinPrompt(
                    code,
                    addresses,
                    shared,
                    onJoin = {
                        typed = null
                        sharing.joinInstead(addresses, code)
                    },
                    onClose = { typed = null },
                )
            }
        }

        // A game screen without a game cannot be reached: AppState drops them when the game is gone.
        is Screen.InGame -> session?.let {
            val setUpAgain: (String) -> Unit = { scope.launch { app.setUpAgain(it, io) } }
            val dimmed = if (screen == Screen.Table) DIMMED_TABLE else DIMMED
            CompositionLocalProvider(LocalHalfVote provides halfVote) {
                StayAwake(dimmed) { InGame(screen, it, app, sharing, signaller, setUpAgain) }
            }
        }
    }

    // Over whatever is open; not while the app is about to be closed for an update.
    app.invitation?.takeUnless { update is UpdateState.Installing }?.let { link ->
        InvitationPrompt(
            link = link,
            standing = shared,
            onJoin = {
                app.answerInvitation()
                // Where joining is watched: how it goes, or why it came to nothing.
                navigator.home()
                navigator.open(Screen.Join)
                scanned = it
                sharing.joinInstead(it.addresses, it.code.toString())
            },
            onClose = app::answerInvitation,
        )
    }
    instead?.let { open ->
        StopHostingPrompt(
            onYes = {
                instead = null
                open()
            },
            onNo = { instead = null },
        )
    }
    deleting?.let { delete ->
        DeleteHostedPrompt(
            onYes = {
                deleting = null
                delete()
            },
            onNo = { deleting = null },
        )
    }
}

/** The open game as the form of New game, with what has been committed by now. */
private fun formOf(app: AppState): String {
    val now = checkNotNull(app.session.state.value)
    val setup = now.game.setup
    val timer = now.log.liveActs.first().events.filterIsInstance<TimerSet>().firstOrNull()?.rules
    return SetupDraft.of(setup.seats, setup.firstSpeaker, setup.ruleset.config, timer).write()
}

/** Joins, and stops sharing the open game before that. One that is followed is let go of by the joining itself. */
private fun SharingActs.joinInstead(addresses: List<String>, code: String) {
    if (state.value.shares) stop()
    join(addresses, code)
}

/** Networks come and go, a hotspot of this device's own too, of which Android tells nobody: so it is looked at again. */
@Composable
private fun RefreshWhileShown(sharing: SharingActs) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, sharing) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                sharing.refresh()
                delay(LOOK_AGAIN)
            }
        }
    }
}

/**
 * The sides of a fight, with the way to the battle on [fight] or, on the [face] of the odds, with what is likely. In a
 * game its [session] is given, and its frame has the way back; outside one, [onBack] is.
 */
@Composable
private fun Odds(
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

/** Combat in a game with both sides set: the seat whose turn it is against [defender]. */
private fun AppState.attack(session: SessionState, mine: Set<SeatId>, defender: SeatId) {
    val game = session.game
    val attacker = game.activeSeat() ?: return
    val kept = combat.matchup(session.id, game.untouchedSides(mine), game)
    combat.choose(session.id, game.sidesOf(kept, attacker, defender), game)
    navigator.open(Screen.Combat)
}

private const val GONE = "The shared game has no battle any more."
private const val ANOTHER = "Another device has begun a new battle."

/** The battle. A start on its screen that finds none it can read leads back to the sides. */
@Composable
private fun Battle(app: AppState, onBack: (() -> Unit)? = null, session: SessionState? = null) {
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

@Composable
private fun InGame(
    screen: Screen.InGame,
    session: SessionState,
    app: AppState,
    sharing: SharingActs,
    signaller: TimerSignaller,
    onSetUpAgain: (form: String) -> Unit,
) {
    val navigator = app.navigator
    val over = session.game.isOver()
    // This device follows another, which asks what is asked once for the whole table.
    val elsewhere = app.session.shared?.elsewhere == true
    var wasOver by remember(session.id) { mutableStateOf(over) }
    LaunchedEffect(over) {
        // On a device that follows, the end is there only once the host has it: too late for leadingToTheWinner.
        if (over && !wasOver && app.session.shared?.elsewhere == true) navigator.switchTo(Screen.Now)
        wasOver = over
    }
    val claims by sharing.claims.collectAsState()
    val claim = askingToCall(sharing::claim)
    if (!claims.asked && !session.readOnly && !over && app.invitation == null) {
        SeatsPrompt(session.game.seatsPlaying(), claims.elsewhere, claim)
    }
    CompositionLocalProvider(LocalMine provides claims.mine, LocalTheirs provides !session.here) {
        Played(screen, session, app, sharing, signaller, elsewhere, onSetUpAgain)
    }
}

@Composable
private fun Played(
    screen: Screen.InGame,
    session: SessionState,
    app: AppState,
    sharing: SharingActs,
    signaller: TimerSignaller,
    elsewhere: Boolean,
    onSetUpAgain: (form: String) -> Unit,
) {
    val navigator = app.navigator
    val shared by sharing.state.collectAsState()
    val orphaned = (shared as? SharingState.Following)?.offersTakeOver == true
    var takingOver by remember { mutableStateOf(false) }
    // The host may come back while the question stands.
    LaunchedEffect(orphaned) { if (!orphaned) takingOver = false }
    if (takingOver && orphaned) {
        TakeOverPrompt(
            onYes = {
                takingOver = false
                sharing.takeOver()
            },
            onNo = { takingOver = false },
        )
    }
    if ((shared as? SharingState.Hosting)?.parted == true) PartedPrompt(sharing::settle)
    val askToTakeOver = { takingOver = true }
    val remedy = if (orphaned) Remedy(TAKE_OVER, askToTakeOver) else null
    val kept = rememberKept(session.id, navigator)
    AdviceGate(app.session, screen) { gated ->
        val act = app.leadingToTheWinner(gated)
        if (!session.readOnly && !elsewhere) {
            key(session.id) {
                EndGamePrompt(
                    session.game,
                    act,
                    declined = app.playingOn.find { it.game == session.id }?.seat,
                    onDecline = { app.playOn(session.id, it) },
                )
            }
        }
        AwayPrompt(
            session,
            app.clock,
            act,
            app::keepLeftSight,
            app::leftSight,
            app::forgetLeftSight,
            ask = !elsewhere,
            lostAt = (shared as? SharingState.Hosting)?.lostAt,
            onLostAsked = sharing::askedForLost,
        )
        TimerCalls(session, app, signaller)
        if (screen == Screen.Table) {
            TableScreen(
                session = session,
                onAct = act,
                onUndo = { app.session.undo(seen = session.log.records.size) },
                onRedo = { app.session.redo(seen = session.log.records.size) },
                clock = app.clock,
                theme = app.theme,
                onTheme = app::chooseTheme,
                look = app.table,
                onLook = app::chooseTable,
                onBack = navigator::back,
                onScore = { navigator.open(Screen.Score) },
                onCombat = { navigator.open(Screen.Combat) },
                remedy = remedy,
                panel = {
                    Now(
                        game = session.game,
                        onAct = act,
                        onAnyway = app.session::perform,
                        onScore = { navigator.open(Screen.Score) },
                        side = false,
                    )
                },
            )
        } else {
            Framed(screen, session, act, app, sharing, askToTakeOver, remedy, kept, onSetUpAgain)
        }
    }
}

/** What was entered and opened on the screens of a game that lie under the visible one. */
private class Kept(
    private val states: SaveableStateHolder,
    private val name: String,
    private val tops: MutableIntState,
) {
    /** The visible screen starts again at its top. */
    fun toTop() {
        tops.intValue++
    }

    /** The visible screen, as it was left when what lay over it has gone. */
    @Composable
    fun Screen(content: @Composable () -> Unit) =
        states.SaveableStateProvider(name) { key(tops.intValue) { content() } }
}

/** [Navigator.visits], counted on when the app starts again and its navigator is a new one, which counts from 0. */
private class Visits(private var count: Int = 0) {
    private var navigator: Navigator? = null
    private var seen = 0

    fun upTo(now: Navigator): Int {
        if (now === navigator) count += now.visits - seen
        navigator = now
        seen = now.visits
        return count
    }

    companion object {
        val Saver = Saver<Visits, Int>({ it.count }, { Visits(it) })
    }
}

/**
 * A screen that back has left, or that a destination was gone to from, is forgotten; but Now is not, so that a vote half
 * entered survives a look at the players.
 */
@Composable
private fun rememberKept(game: GameId, navigator: Navigator): Kept {
    val states = rememberSaveableStateHolder()
    val visit = rememberSaveable(saver = Visits.Saver) { Visits() }.upTo(navigator)
    val keys = navigator.screens.mapIndexed { depth, screen ->
        if (screen == Screen.Now) "${game.value} Now" else "${game.value} $visit $depth $screen"
    }
    val known = remember { mutableSetOf<String>() }
    LaunchedEffect(keys) {
        (known - keys.toSet()).forEach(states::removeState)
        known.clear()
        known += keys
    }
    // Out here, because Table view takes the frame of the other screens away.
    // Now has its own, as what is kept under one count is not found under another.
    val topsOfNow = rememberSaveable { mutableIntStateOf(0) }
    val tops = rememberSaveable { mutableIntStateOf(0) }
    return Kept(states, keys.last(), if (navigator.screens.last() == Screen.Now) topsOfNow else tops)
}

/** What ends the game leads to Now from wherever it was asked for: the winner is there, and the way to the summary. */
private fun AppState.leadingToTheWinner(act: (Command) -> Unit): (Command) -> Unit = { command ->
    val before = session.state.value?.game?.isOver()
    act(command)
    if (before == false && session.state.value?.game?.isOver() == true) navigator.switchTo(Screen.Now)
}

/** Now with what the other features put into it. [onAnyway] acts past any advice; for the rest see [NowScreen]. */
@Composable
private fun Now(
    game: GameState,
    onAct: (Command) -> Unit,
    onAnyway: (Command) -> Unit,
    onScore: () -> Unit,
    onPlayer: ((SeatId) -> Unit)? = null,
    onAttack: ((SeatId) -> Unit)? = null,
    onSummary: (() -> Unit)? = null,
    onHome: (() -> Unit)? = null,
    side: Boolean = true,
) = NowScreen(
    state = game,
    onAct = onAct,
    agenda = { AgendaPanel(game, onAct, onAnyway, it, side) },
    // The board of the score screen, with its players in initiative order.
    scoring = { ObjectiveBoard(game, onAct, order = game.seatsInOrder(), scoringOnly = true) },
    reveal = { onPick, onClose -> RevealPicker(game, onPick, onClose) },
    onScore = onScore,
    onPlayer = onPlayer,
    onAttack = onAttack,
    onSummary = onSummary,
    onHome = onHome,
    side = side,
)

/** For a meal, or a talk that is nobody's time. Playing on ends a pause that was forgotten. */
private fun pauseAct(game: GameState, onAct: (Command) -> Unit) = if (game.clock.paused) {
    MenuAct("Resume", OrreryIcons.Resume) { onAct { resumeClock() } }
} else {
    MenuAct("Pause", OrreryIcons.Pause) { onAct { pauseClock() } }
}

/** Every screen of a game but the table view. */
@Composable
private fun Framed(
    screen: Screen.InGame,
    session: SessionState,
    act: (Command) -> Unit,
    app: AppState,
    sharing: SharingActs,
    onTakeOver: () -> Unit,
    remedy: Remedy?,
    kept: Kept,
    onSetUpAgain: (form: String) -> Unit,
) {
    val navigator = app.navigator
    val shared by sharing.state.collectAsState()
    val claims by sharing.claims.collectAsState()
    val game = session.game
    // The seat whose row was tapped on Now, for Players to open on; after a start on a faction's entry, the seat that
    // led there.
    var asked by remember {
        mutableStateOf(navigator.screens.filterIsInstance<Screen.FactionEntry>().lastOrNull()?.let { SeatId(it.seat) })
    }
    val timer = rememberTimer(app.clock, game)
    // Only whether there is a countdown, which has its own Pause: its digits would compose all of this every second.
    val inStrip by remember(timer) { derivedStateOf { timer?.countdown != null } }
    val systemBack = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
    GameFrame(
        session = session,
        screen = screen,
        onSwitch = {
            asked = null
            if (it == screen) {
                kept.toTop()
            } else {
                navigator.switchTo(it)
            }
        },
        onUndo = { app.session.undo(seen = session.log.records.size) },
        onRedo = { app.session.redo(seen = session.log.records.size) },
        destination = navigator.destination,
        pause = pauseAct(game, act).takeUnless { inStrip || session.readOnly || game.isOver() },
        onOpen = navigator::open,
        onHome = navigator::home,
        // The arrow is system back where a screen closes what is open on it before it leaves.
        onBack = {
            if (screen == Screen.Reference || screen is Screen.FactionEntry || screen == Screen.Devices) {
                systemBack.onBackPressed()
            } else {
                navigator.back()
            }
        },
        timer = {
            TimerStrip(
                timer,
                large = screen == Screen.Now,
                onAct = act,
                onOpen = { navigator.open(Screen.Timer) }.takeIf { screen != Screen.Timer },
            )
            val battle = app.combat.shared?.of(session.id)?.course
            if (battle?.now?.step != null && screen == Screen.Now) {
                BattleWay(battle, game) { navigator.open(Screen.Fight) }
            }
        },
        remedy = remedy.takeIf { screen != Screen.Devices },
        waiting = (shared as? SharingState.Following)?.waiting == true,
    ) {
        kept.Screen {
            when (screen) {
                Screen.Now -> Now(
                    game = game,
                    onAct = act,
                    onAnyway = app.session::perform,
                    onScore = { navigator.switchTo(Screen.Score) },
                    onPlayer = {
                        asked = it
                        navigator.switchTo(Screen.Players)
                    },
                    onAttack = { app.attack(session, claims.mine, it) },
                    // A game that is over opens the timeline on its summary.
                    onSummary = { navigator.open(Screen.Timeline) },
                    onHome = navigator::home,
                )

                Screen.Score -> ScoreScreen(game, act)

                Screen.Players -> PlayersScreen(game, act, initial = asked) { seat, faction ->
                    navigator.open(Screen.FactionEntry(faction.value, seat.index))
                }

                Screen.Seats -> SeatsScreen(
                    game,
                    act,
                    // Only while the game is nothing but its creation, and this device's own.
                    onSetUpAgain = { onSetUpAgain(formOf(app)) }.takeIf {
                        session.log.records.size == 1 && !session.readOnly &&
                            (shared as? SharingState.Alone)?.hosts == false
                    },
                ) {
                    // Only a shared game asks who plays here.
                    if (shared is SharingState.Hosting || shared is SharingState.Following) {
                        SeatsElsewhere { navigator.open(Screen.Devices) }
                    }
                }

                Screen.Tools -> ToolsScreen(tools(session, shared, navigator))

                Screen.Devices -> {
                    RefreshWhileShown(sharing)
                    DevicesScreen(
                        shared,
                        onShare = sharing::host,
                        onStop = sharing::stop,
                        onLeave = sharing::leave,
                        onTakeOver = onTakeOver,
                        onNewCode = sharing::newCode,
                        seats = game.seatsPlaying(),
                        claims = claims,
                        onClaim = askingToCall(sharing::claim),
                        onAllowCalls = wayToAllowCalls(),
                    )
                }

                Screen.Combat -> Odds(app, Screen.Fight, session = session)

                Screen.Odds -> Odds(app, Screen.Fight, session = session, face = CombatFace.Odds)

                Screen.Fight -> Battle(app, session = session)

                Screen.Reference -> ReferenceScreen(session.catalog, ruleset = game.setup.ruleset)

                is Screen.FactionEntry -> ReferenceScreen(
                    session.catalog,
                    ruleset = game.setup.ruleset,
                    about = EntryKey(EntryKind.Faction, screen.faction),
                )

                Screen.Laws -> LawsScreen(game, act)

                Screen.Frontier -> FrontierScreen(game, act)

                Screen.Timeline -> TimelineScreen(
                    session,
                    act,
                    onUndo = { app.session.undo(it, seen = session.log.records.size) },
                    onShare = rememberImageShare(),
                )

                Screen.Timer -> TimerScreen(
                    game,
                    timer,
                    app.timerSignals,
                    app::chooseTimerSignals,
                    act,
                    session.log.lastTimerRules(),
                )

                Screen.Table -> Unit
            }
        }
    }
}

/** The rows of Tools. Their names are what tests and scripts tap; the support says how things stand. */
private fun tools(session: SessionState, shared: SharingState, navigator: Navigator): List<ToolGroup> {
    fun tool(icon: ImageVector, name: String, support: String, screen: Screen.InGame) =
        Tool(icon, name, support) { navigator.open(screen) }

    val game = session.game
    val laws = game.laws().size
    val expedition = if (session.ruleset.hasExpedition) {
        val slices = game.expedition()
        val claimed = slices.count { it.claimant != null }
        tool(OrreryIcons.Expedition, "Expedition", "$claimed of ${slices.size} slices claimed", Screen.Frontier)
    } else {
        null
    }
    // With Thunder's Edge they stand on the Expedition screen.
    val inPlay = session.ruleset.galacticEventsInPlay().size
    val events = tool(OrreryIcons.Galaxy, GALACTIC_EVENTS, "$inPlay in play", Screen.Frontier)
        .takeIf { expedition == null && inPlay > 0 }
    val timer = game.clock.timer.rules
        ?.let { "${countdown(it.turn)} a turn, bank ${countdown(it.bank)}" } ?: "Off"
    return listOf(
        // Both are set up as the table sits down, so they stand first, in sight without scrolling.
        ToolGroup(
            null,
            listOf(
                tool(OrreryIcons.Table, "Table view", "Put the turn in the middle of the table", Screen.Table),
                tool(OrreryIcons.Devices, "Several devices", shared.inWords() ?: "Only on this device", Screen.Devices),
            ),
        ),
        ToolGroup(
            "Look up",
            listOf(
                tool(OrreryIcons.Combat, "Combat", "Fight a battle out", Screen.Combat),
                tool(OrreryIcons.Odds, "Odds", "What is likely, if you want to know", Screen.Odds),
                tool(OrreryIcons.Rules, "Reference", "Rules, cards and factions", Screen.Reference),
                tool(OrreryIcons.Laws, "Laws", if (laws == 0) "None in play" else "$laws in play", Screen.Laws),
            ),
        ),
        ToolGroup(
            "This game",
            listOfNotNull(
                expedition,
                events,
                tool(OrreryIcons.Timeline, "Timeline", "What happened, corrections and the summary", Screen.Timeline),
                tool(OrreryIcons.Timer, "Timer", timer, Screen.Timer),
                tool(OrreryIcons.Seats, "Seats", "Players and game options", Screen.Seats),
            ),
        ),
        ToolGroup(
            null,
            listOf(Tool(OrreryIcons.Games, "All games", "Back to Home; this game is kept", navigator::home)),
        ),
    )
}
