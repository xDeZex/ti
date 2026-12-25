package orrery.app

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import orrery.app.platform.rememberImageShare
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.agenda.LawsScreen
import orrery.app.ui.combat.BattleWay
import orrery.app.ui.combat.CombatFace
import orrery.app.ui.combat.sidesOf
import orrery.app.ui.combat.untouchedSides
import orrery.app.ui.design.LocalMine
import orrery.app.ui.design.LocalTheirs
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Remedy
import orrery.app.ui.design.TimerStrip
import orrery.app.ui.design.rememberTimer
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.now.NowScreen
import orrery.app.ui.players.PlayersScreen
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.score.EndGamePrompt
import orrery.app.ui.score.ObjectiveBoard
import orrery.app.ui.score.RevealPicker
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SeatsScreen
import orrery.app.ui.setup.SetupDraft
import orrery.app.ui.share.DevicesScreen
import orrery.app.ui.share.PartedPrompt
import orrery.app.ui.share.SeatsElsewhere
import orrery.app.ui.share.SeatsPrompt
import orrery.app.ui.share.TAKE_OVER
import orrery.app.ui.share.TakeOverPrompt
import orrery.app.ui.table.AwayPrompt
import orrery.app.ui.table.TableScreen
import orrery.app.ui.timeline.TimelineScreen
import orrery.app.ui.timer.TimerScreen
import orrery.app.ui.tools.ToolsScreen
import orrery.catalog.reference.EntryKey
import orrery.catalog.reference.EntryKind
import orrery.game.SeatId
import orrery.game.clock.lastTimerRules
import orrery.game.clock.pauseClock
import orrery.game.clock.resumeClock
import orrery.game.event.TimerSet
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.seatsInOrder
import orrery.game.score.isOver
import orrery.game.setup.seatsPlaying

/** How soon a network that has come or gone is seen where this device's addresses are shown. */
private val LOOK_AGAIN = 3.seconds

/** The open game as the form of New game, with what has been committed by now. */
private fun formOf(app: AppState): String {
    val now = checkNotNull(app.session.state.value)
    val setup = now.game.setup
    val timer = now.log.liveActs.first().events.filterIsInstance<TimerSet>().firstOrNull()?.rules
    return SetupDraft.of(setup.seats, setup.firstSpeaker, setup.ruleset.config, timer).write()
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

/** Combat in a game with both sides set: the seat whose turn it is against [defender]. */
private fun AppState.attack(session: SessionState, mine: Set<SeatId>, defender: SeatId) {
    val game = session.game
    val attacker = game.activeSeat() ?: return
    val kept = combat.matchup(session.id, game.untouchedSides(mine), game)
    combat.choose(session.id, game.sidesOf(kept, attacker, defender), game)
    navigator.open(Screen.Combat)
}

/** Undoes what the button offered when [session] was shown, and says so instead if the game has moved on. */
private fun AppState.undoShown(session: SessionState) = this.session.undo(seen = session.log.records.size)

/** [undoShown], the other way. */
private fun AppState.redoShown(session: SessionState) = this.session.redo(seen = session.log.records.size)

@Composable
internal fun InGame(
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
                onUndo = { app.undoShown(session) },
                onRedo = { app.redoShown(session) },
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
        onUndo = { app.undoShown(session) },
        onRedo = { app.redoShown(session) },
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
