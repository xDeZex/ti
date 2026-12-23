package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.agenda.AgendaPanel
import orrery.app.ui.agenda.LawsScreen
import orrery.app.ui.archive.ArchiveScreen
import orrery.app.ui.combat.CombatScreen
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.frontier.FrontierScreen
import orrery.app.ui.galaxy.GalaxyScreen
import orrery.app.ui.home.GameEntry
import orrery.app.ui.home.HomeScreen
import orrery.app.ui.now.NowScreen
import orrery.app.ui.players.PlayersScreen
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.score.ScoreScreen
import orrery.app.ui.setup.SetupScreen
import orrery.app.ui.table.TableScreen
import orrery.app.ui.timeline.TimelineScreen
import orrery.app.ui.tools.Tool
import orrery.app.ui.tools.ToolsScreen
import orrery.app.update.UpdateState
import orrery.combat.Matchup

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
    BackHandler(enabled = navigator.canGoBack, onBack = navigator::back)

    // Android closes the app when it has installed the update, so no game can be opened until then.
    when (val screen = if (update is UpdateState.Installing) Screen.About else navigator.current) {
        Screen.Home -> {
            val games by produceState<List<GameEntry>>(emptyList()) { value = withContext(io) { app.savedGames() } }
            HomeScreen(
                appName = appName,
                versionName = versionName,
                games = games,
                newVersion = update.release?.versionName,
                onNewGame = { navigator.open(Screen.Setup) },
                onOpen = app::openGame,
                onArchive = { navigator.open(Screen.Archive) },
                onGalaxy = { navigator.open(Screen.Galaxy) },
                onCombat = { navigator.open(Screen.Battle) },
                onReference = { navigator.open(Screen.Library) },
                onAbout = { navigator.open(Screen.About) },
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

        Screen.Setup -> SetupScreen(onStart = app::startGame, onBack = navigator::back)

        Screen.Archive -> ArchiveScreen(onBack = navigator::back)

        Screen.Galaxy -> GalaxyScreen(app.catalog, onBack = navigator::back)

        Screen.Battle -> CombatScreen(app.catalog, matchup, { matchup = it }, onBack = navigator::back)

        Screen.Library -> ReferenceScreen(app.catalog, onBack = navigator::back)

        // A game screen without a game cannot be reached: AppState drops them when the game is gone.
        is Screen.InGame -> session?.let { InGame(screen, it, app, matchup) { next -> matchup = next } }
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
    val game = session.game
    val act = app.session::perform
    if (screen == Screen.Table) {
        TableScreen(game, act, navigator::back)
        return
    }
    GameFrame(session, screen, navigator::switchTo, app.session::undo, app.session::redo) {
        when (screen) {
            Screen.Now -> NowScreen(
                state = game,
                onAct = act,
                agenda = { AgendaPanel(game, act) },
                score = if (LocalExpanded.current) ({ ScoreScreen(game, act) }) else null,
            )

            Screen.Score -> ScoreScreen(game, act)

            Screen.Players -> PlayersScreen(game, act)

            Screen.Tools -> ToolsScreen(
                listOf(
                    Tool("Table view") { navigator.open(Screen.Table) },
                    Tool("Combat odds") { navigator.open(Screen.Combat) },
                    Tool("Reference") { navigator.open(Screen.Reference) },
                    Tool("Laws") { navigator.open(Screen.Laws) },
                    Tool("Timeline") { navigator.open(Screen.Timeline) },
                    Tool("Expedition") { navigator.open(Screen.Frontier) },
                    Tool("All games", navigator::home),
                ),
            )

            Screen.Combat -> CombatScreen(session.catalog, matchup, onMatchup)

            Screen.Reference -> ReferenceScreen(session.catalog, ruleset = game.setup.ruleset)

            Screen.Laws -> LawsScreen(game, act)

            Screen.Frontier -> FrontierScreen(game, act)

            Screen.Timeline -> TimelineScreen(session.log, game, act)

            Screen.Table -> Unit
        }
    }
}
