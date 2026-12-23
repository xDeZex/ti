package orrery.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import orrery.app.platform.HttpsClient
import orrery.app.platform.SessionInstaller
import orrery.app.platform.SystemClock
import orrery.app.update.Updater
import orrery.catalog.Catalog
import orrery.store.SettingsFile

/** Everything that lives as long as the process. */
class AppGraph(context: Context) {
    /** On the main thread, which is where all app state changes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val catalog: Deferred<Catalog> = scope.async(Dispatchers.Default) { Catalog.load() }

    val installer = SessionInstaller(context)

    val updater = Updater(
        installedVersion = BuildConfig.VERSION_CODE,
        http = HttpsClient,
        clock = SystemClock,
        settings = SettingsFile(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "settings.json"),
        fileSystem = FileSystem.SYSTEM,
        directory = context.cacheDir.toOkioPath() / "update",
        installer = installer,
        io = Dispatchers.IO,
    )
}
