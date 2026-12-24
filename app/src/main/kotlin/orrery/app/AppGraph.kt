package orrery.app

import android.content.Context
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import orrery.app.platform.AndroidNotices
import orrery.app.platform.DeviceAlarm
import orrery.app.platform.HttpsClient
import orrery.app.platform.NsdNearby
import orrery.app.platform.SessionInstaller
import orrery.app.platform.SystemClock
import orrery.app.platform.TcpNetwork
import orrery.app.platform.lastCrashAt
import orrery.app.platform.localRoute
import orrery.app.platform.secureRandom
import orrery.app.update.Updater
import orrery.catalog.Catalog
import orrery.store.BattleFile
import orrery.store.GameFiles
import orrery.store.MembershipFile
import orrery.store.SettingsFile

/** Everything that lives as long as the process. */
class AppGraph(context: Context) {
    /** On the main thread, which is where all app state changes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val files = context.filesDir.toOkioPath()
    private val settings = SettingsFile(FileSystem.SYSTEM, files / "settings.json")

    val app: Deferred<AppState> = scope.async(Dispatchers.IO) {
        AppState(
            catalog = Catalog.load(),
            files = GameFiles(FileSystem.SYSTEM, files / "games"),
            members = MembershipFile(FileSystem.SYSTEM, files / "sharing.json"),
            settings = settings,
            battle = BattleFile(FileSystem.SYSTEM, files / "battle.json"),
            sides = BattleFile(FileSystem.SYSTEM, files / "sides.json"),
            aside = BattleFile(FileSystem.SYSTEM, files / "aside.json"),
            sharedBattle = { BattleFile(FileSystem.SYSTEM, files / "battles" / "${it.value}.json") },
            clock = SystemClock,
            random = Random.Default,
            alarm = DeviceAlarm(context.applicationContext),
            crashedAt = context.lastCrashAt(),
            means = SharingMeans(
                scope,
                Dispatchers.IO,
                TcpNetwork(localRoute(context.applicationContext)),
                ::secureRandom,
                nearby = NsdNearby(context.applicationContext, ::secureRandom),
            ),
        )
    }

    /** What a shared game does while the app is out of sight; nothing for any other. */
    val background = Background(AndroidNotices(context.applicationContext))

    init {
        scope.launch {
            val app = app.await()
            val acts = app.session.state.map { it?.log?.records?.size ?: 0 }
            background.run(app.sharing.state, acts, app.sharing.seen, app.sharing.keptRunning, app.calls)
        }
    }

    val installer = SessionInstaller(context)

    val updater = Updater(
        installedVersion = BuildConfig.VERSION_CODE,
        http = HttpsClient,
        clock = SystemClock,
        settings = settings,
        fileSystem = FileSystem.SYSTEM,
        directory = context.cacheDir.toOkioPath() / "update",
        installer = installer,
        mayClose = { evenShared -> app.await().run { if (evenShared) nothingOnScreen else nothingOpen } },
        io = Dispatchers.IO,
    )
}
