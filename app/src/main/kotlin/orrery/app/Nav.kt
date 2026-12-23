package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import orrery.app.platform.rememberImageShare
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.agenda.LawsScreen
import orrery.app.ui.archive.ArchiveScreen
import orrery.app.ui.combat.CombatScreen
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.FightScreen
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.TimerStrip
import orrery.app.ui.design.countdown
import orrery.app.ui.design.rememberTimer
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.galaxy.GalaxyScreen
import orrery.app.ui.home.HomeScreen
import orrery.app.ui.now.NowScreen
import orrery.app.ui.players.PlayersScreen
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.score.EndGamePrompt
import orrery.app.ui.score.ObjectiveBoard
import orrery.app.ui.score.RevealPicker
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SeatsScreen
import orrery.app.ui.setup.SetupScreen
import orrery.app.ui.table.AwayPrompt
import orrery.app.ui.table.TableScreen
import orrery.app.ui.timeline.TimelineScreen
import orrery.app.ui.timer.TimerScreen
import orrery.app.ui.tools.Tool
import orrery.app.ui.tools.ToolGroup
import orrery.app.ui.tools.ToolsScreen
import orrery.app.update.UpdateState
import orrery.combat.fight
import orrery.game.SeatId
import orrery.game.agenda.laws
import orrery.game.clock.lastTimerRules
import orrery.game.frontier.expedition
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.seatsInOrder
import orrery.game.score.isOver
import orrery.game.setup.seat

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
) {
    val navigator = app.navigator
    val session by app.session.state.collectAsState()
    // What a finished draft fills into setup; the galaxy is kept meanwhile, so back returns to the draft.
    var drafted by remember { mutableStateOf<DraftedTable?>(null) }
    val galaxy = rememberSaveableStateHolder()
    // Which of its two views the galaxy opens on.
    var draftFirst by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = navigator.canGoBack, onBack = navigator::back)

    fun openGalaxy(onDraft: Boolean) {
        galaxy.removeState("galaxy")
        draftFirst = onDraft
        navigator.open(Screen.Galaxy)
    }

    // Android closes the app when it has installed the update, so no game can be opened until then.
    when (val screen = if (update is UpdateState.Installing) Screen.About else navigator.current) {
        Screen.Home -> {
            val games by produceState<List<GameEntry>>(emptyList(), app.unopened) {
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
                onOpen = app::openGame,
                onArchive = { navigator.open(Screen.Archive) },
                onGalaxy = { openGalaxy(onDraft = false) },
                onCombat = { navigator.open(Screen.Battle) },
                onReference = { navigator.open(Screen.Library) },
                onAbout = { navigator.open(Screen.About) },
                afterCrash = app.afterCrash,
            )
        }

        Screen.About -> AboutScreen(
            appName = appName,
            versionName = versionName,
            update = update,
            onCheck = onCheck,
            onUpdate = onUpdate,
            onBack = navigator::back,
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
            lastConfig = app.lastConfig,
            lastTimer = app.lastTimer,
            onDraftFirst = {
                drafted = null
                openGalaxy(onDraft = true)
            },
        )

        Screen.Archive -> ArchiveRoute(app, io) { archive ->
            ArchiveScreen(archive, app.catalog, onOpen = app::openGame, onBack = navigator::back)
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
            )
        }

        Screen.Battle -> Odds(app, Screen.Skirmish, onBack = navigator::back)

        Screen.Skirmish -> Battle(app, onBack = navigator::back)

        Screen.Library -> ReferenceScreen(app.catalog, onBack = navigator::back)

        // A game screen without a game cannot be reached: AppState drops them when the game is gone.
        is Screen.InGame -> session?.let { StayAwake { InGame(screen, it, app) } }
    }
}

/**
 * The odds, with the way to the battle on [fight]. In a game its [session] is given, and its frame has the way back;
 * outside one, [onBack] is.
 */
@Composable
private fun Odds(app: AppState, fight: Screen, onBack: (() -> Unit)? = null, session: SessionState? = null) {
    val combat = app.combat
    val matchup = combat.matchup(session?.id)
    val running = combat.battle(session?.id)?.now?.takeIf { it.matchup == matchup && it.ending == null }
    CombatScreen(
        catalog = app.catalog,
        matchup = matchup,
        onChange = { combat.choose(session?.id, it) },
        onBack = onBack,
        game = session?.game,
        round = running?.round,
        onFight = {
            if (running == null) {
                matchup.fight(app.catalog, app.random.nextLong())?.let { combat.play(session?.id, Course(it)) }
            }
            app.navigator.open(fight)
        },
    )
}

/** The battle. A start on its screen that finds none it can read leads back to the odds. */
@Composable
private fun Battle(app: AppState, onBack: (() -> Unit)? = null, session: SessionState? = null) {
    val battle = app.combat.battle(session?.id)
    if (battle == null) {
        LaunchedEffect(Unit) { app.navigator.back() }
        return
    }
    FightScreen(
        catalog = app.catalog,
        course = battle,
        onCourse = { app.combat.play(session?.id, it) },
        seed = app.random::nextLong,
        onDone = {
            app.combat.done()
            app.navigator.back()
        },
        onBack = onBack,
        game = session?.game,
    )
}

@Composable
private fun InGame(screen: Screen.InGame, session: SessionState, app: AppState) {
    val navigator = app.navigator
    AdviceGate(app.session, screen) { gated ->
        val act = app.leadingToTheWinner(gated)
        if (!session.readOnly) EndGamePrompt(session.game, act)
        AwayPrompt(session, app.clock, act, app::keepLeftSight, app::leftSight, app::forgetLeftSight)
        TimerCalls(session, app)
        if (screen == Screen.Table) {
            TableScreen(
                session = session,
                onAct = act,
                onUndo = app.session::undo,
                onRedo = app.session::redo,
                clock = app.clock,
                theme = app.theme,
                onTheme = app::chooseTheme,
                look = app.table,
                onLook = app::chooseTable,
                onBack = navigator::back,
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
            Framed(screen, session, act, app)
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
    onSummary: (() -> Unit)? = null,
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
    onSummary = onSummary,
    side = side,
)

/** Every screen of a game but the table view. */
@Composable
private fun Framed(screen: Screen.InGame, session: SessionState, act: (Command) -> Unit, app: AppState) {
    val navigator = app.navigator
    val game = session.game
    // The seat whose row was tapped on Now, for Players to open on.
    var asked by remember { mutableStateOf<SeatId?>(null) }
    // Counts the taps on the destination that is shown: what is keyed to it starts again at its top.
    var tops by rememberSaveable { mutableIntStateOf(0) }
    val timer = rememberTimer(app.clock, game)
    GameFrame(
        session = session,
        screen = screen,
        onSwitch = {
            asked = null
            if (it == screen) {
                tops++
            } else {
                navigator.switchTo(it)
            }
        },
        onUndo = app.session::undo,
        onRedo = app.session::redo,
        destination = navigator.destination,
        onOpen = navigator::open,
        onBack = navigator::back,
        timer = {
            TimerStrip(
                timer,
                large = screen == Screen.Now,
                onAct = act,
                onOpen = { navigator.open(Screen.Timer) }.takeIf { screen != Screen.Timer },
            )
        },
    ) {
        key(tops) {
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
                    // A game that is over opens the timeline on its summary.
                    onSummary = { navigator.open(Screen.Timeline) },
                )

                Screen.Score -> ScoreScreen(game, act)

                Screen.Players -> PlayersScreen(game, act, initial = asked)

                Screen.Seats -> SeatsScreen(game, act)

                Screen.Tools -> ToolsScreen(tools(session, navigator))

                Screen.Combat -> Odds(app, Screen.Fight, session = session)

                Screen.Fight -> Battle(app, session = session)

                Screen.Reference -> ReferenceScreen(session.catalog, ruleset = game.setup.ruleset)

                Screen.Laws -> LawsScreen(game, act)

                Screen.Frontier -> FrontierScreen(game, act)

                Screen.Timeline -> TimelineScreen(session, act, app.session::undo, rememberImageShare())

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
private fun tools(session: SessionState, navigator: Navigator): List<ToolGroup> {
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
    val timer = game.clock.timer.rules
        ?.let { "${countdown(it.turn)} a turn, bank ${countdown(it.bank)}" } ?: "Off"
    return listOf(
        ToolGroup(
            null,
            listOf(tool(OrreryIcons.Table, "Table view", "Put the turn in the middle of the table", Screen.Table)),
        ),
        ToolGroup(
            "Look up",
            listOf(
                tool(OrreryIcons.Combat, "Combat odds", "Who is likely to win a fight", Screen.Combat),
                tool(OrreryIcons.Rules, "Reference", "Rules, cards and factions", Screen.Reference),
                tool(OrreryIcons.Laws, "Laws", if (laws == 0) "None in play" else "$laws in play", Screen.Laws),
            ),
        ),
        ToolGroup(
            "This game",
            listOfNotNull(
                expedition,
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
