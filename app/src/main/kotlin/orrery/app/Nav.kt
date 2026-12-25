package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.agenda.HalfVote
import orrery.app.ui.agenda.LocalHalfVote
import orrery.app.ui.archive.ArchiveScreen
import orrery.app.ui.combat.CombatFace
import orrery.app.ui.combat.keptAfterKill
import orrery.app.ui.galaxy.GalaxyScreen
import orrery.app.ui.home.HomeScreen
import orrery.app.ui.home.SharedGame
import orrery.app.ui.reference.ReferenceScreen
import orrery.app.ui.setup.SetupScreen
import orrery.app.ui.share.DeleteHostedPrompt
import orrery.app.ui.share.InvitationPrompt
import orrery.app.ui.share.JoinPrompt
import orrery.app.ui.share.JoinScreen
import orrery.app.ui.share.StopHostingPrompt
import orrery.app.ui.share.hostsNearby
import orrery.app.update.UpdateState
import orrery.game.GameId
import orrery.sync.Invitation

/** The whole app below the theme, and where features meet, with the route files beside it. */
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

/** Joins, and stops sharing the open game before that. One that is followed is let go of by the joining itself. */
private fun SharingActs.joinInstead(addresses: List<String>, code: String) {
    if (state.value.shares) stop()
    join(addresses, code)
}
