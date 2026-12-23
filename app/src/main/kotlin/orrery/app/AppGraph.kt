package orrery.app

import android.content.Context
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import orrery.app.platform.DeviceAlarm
import orrery.app.platform.HttpsClient
import orrery.app.platform.SessionInstaller
import orrery.app.platform.SystemClock
import orrery.app.platform.lastCrashAt
import orrery.app.update.Updater
import orrery.catalog.Catalog
import orrery.store.BattleFile
import orrery.store.GameFiles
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
            settings = settings,
            battle = BattleFile(FileSystem.SYSTEM, files / "battle.json"),
            clock = SystemClock,
            random = Random.Default,
            alarm = DeviceAlarm(context.applicationContext),
            crashedAt = context.lastCrashAt(),
        )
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
        mayClose = { app.await().nothingOpen },
        io = Dispatchers.IO,
    )
}
