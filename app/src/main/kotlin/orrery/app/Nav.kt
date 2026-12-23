package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import orrery.app.platform.rememberImageShare
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.agenda.LawsScreen
import orrery.app.ui.archive.ArchiveScreen
import orrery.app.ui.combat.CombatScreen
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.galaxy.GalaxyScreen
import orrery.app.ui.home.HomeScreen
import orrery.app.ui.now.NowScreen
import orrery.app.ui.players.PlayersScreen
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.score.EndGamePrompt
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SeatsScreen
import orrery.app.ui.setup.SetupScreen
import orrery.app.ui.table.AwayPrompt
import orrery.app.ui.table.TableScreen
import orrery.app.ui.timeline.TimelineScreen
import orrery.app.ui.tools.Tool
import orrery.app.ui.tools.ToolsScreen
import orrery.app.update.UpdateState
import orrery.combat.Matchup
import orrery.game.log.Command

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
    // Kept while someone looks something up in between.
    var matchup by remember { mutableStateOf(Matchup()) }
    // What a finished draft fills into setup; the galaxy is kept meanwhile, so back returns to the draft.
    var drafted by remember { mutableStateOf<DraftedTable?>(null) }
    val galaxy = rememberSaveableStateHolder()
    BackHandler(enabled = navigator.canGoBack, onBack = navigator::back)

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
                onGalaxy = {
                    galaxy.removeState("galaxy")
                    navigator.open(Screen.Galaxy)
                },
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
        )

        Screen.Archive -> ArchiveRoute(app, io) { archive ->
            ArchiveScreen(
                games = archive.games,
                statistics = archive.statistics,
                catalog = app.catalog,
                onOpen = app::openGame,
                onDelete = archive.delete,
                deleted = archive.deleted,
                onRestore = archive.restore,
                onExport = archive.export,
                onExportAll = archive.exportAll,
                onImport = archive.import,
                longer = archive.longer,
                onReplace = archive.replace,
                onKeep = archive.keep,
                message = archive.message,
                onBack = navigator::back,
            )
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
            )
        }

        Screen.Battle -> CombatScreen(app.catalog, matchup, { matchup = it }, onBack = navigator::back)

        Screen.Library -> ReferenceScreen(app.catalog, onBack = navigator::back)

        // A game screen without a game cannot be reached: AppState drops them when the game is gone.
        is Screen.InGame -> session?.let { StayAwake { InGame(screen, it, app, matchup) { next -> matchup = next } } }
    }
}

@Composable
private fun InGame(
    screen: Screen.InGame,
    session: SessionState,
    app: AppState,
    matchup: Matchup,
    onMatchup: (Matchup) -> Unit,
) {
    val navigator = app.navigator
    AdviceGate(app.session, screen) { act ->
        if (!session.readOnly) EndGamePrompt(session.game, act)
        AwayPrompt(session, app.clock, act)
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
                    NowScreen(
                        state = session.game,
                        onAct = act,
                        agenda = { AgendaPanel(session.game, act) },
                        onScore = { navigator.open(Screen.Score) },
                    )
                },
            )
        } else {
            Framed(screen, session, act, app, matchup, onMatchup)
        }
    }
}

/** Every screen of a game but the table view. */
@Composable
private fun Framed(
    screen: Screen.InGame,
    session: SessionState,
    act: (Command) -> Unit,
    app: AppState,
    matchup: Matchup,
    onMatchup: (Matchup) -> Unit,
) {
    val navigator = app.navigator
    val game = session.game
    GameFrame(session, screen, navigator::switchTo, app.session::undo, app.session::redo) {
        when (screen) {
            Screen.Now -> NowScreen(
                state = game,
                onAct = act,
                agenda = { AgendaPanel(game, act) },
                score = if (LocalExpanded.current) ({ ScoreScreen(game, act) }) else null,
                onScore = { navigator.switchTo(Screen.Score) },
                // A game that is over opens the timeline on its summary.
                onSummary = { navigator.open(Screen.Timeline) },
            )

            Screen.Score -> ScoreScreen(game, act)

            Screen.Players -> PlayersScreen(game, act)

            Screen.Seats -> SeatsScreen(game, act)

            Screen.Tools -> ToolsScreen(
                listOfNotNull(
                    Tool("Table view") { navigator.open(Screen.Table) },
                    Tool("Combat odds") { navigator.open(Screen.Combat) },
                    Tool("Reference") { navigator.open(Screen.Reference) },
                    Tool("Laws") { navigator.open(Screen.Laws) },
                    Tool("Seats") { navigator.open(Screen.Seats) },
                    Tool("Timeline") { navigator.open(Screen.Timeline) },
                    Tool("Expedition") { navigator.open(Screen.Frontier) }.takeIf { session.ruleset.hasExpedition },
                    Tool("All games", navigator::home),
                ),
            )

            Screen.Combat -> CombatScreen(session.catalog, matchup, onMatchup, game = game)

            Screen.Reference -> ReferenceScreen(session.catalog, ruleset = game.setup.ruleset)

            Screen.Laws -> LawsScreen(game, act)

            Screen.Frontier -> FrontierScreen(game, act)

            Screen.Timeline ->
                TimelineScreen(session, act, app.session::undo, app.session::redo, rememberImageShare())

            Screen.Table -> Unit
        }
    }
}
