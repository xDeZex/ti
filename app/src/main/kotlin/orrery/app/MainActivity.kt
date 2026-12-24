package orrery.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import orrery.app.ui.design.OrreryTheme
import orrery.store.Theme

class MainActivity : ComponentActivity() {
    private val graph get() = (application as App).graph

    private val confirmInstall = registerForActivityResult(StartActivityForResult()) {
        graph.installer.confirmationClosed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showInstallConfirmations()
        // A start after the system took the activity away comes with the intent that was answered before.
        if (savedInstanceState == null) follow(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { graph.app.await().sharing.whileSeen() }
        }

        val appName = applicationInfo.loadLabel(packageManager).toString()
        setContent {
            val app by produceState<AppState?>(null) { value = graph.app.await() }
            val update by graph.updater.state.collectAsState()
            val day = app?.theme == Theme.Day
            LaunchedEffect(day) { drawBehindSystemBars(day) }
            OrreryTheme(day = day) {
                // Until then the launch window's ink stays, for a moment.
                app?.let {
                    OrreryApp(
                        appName = appName,
                        versionName = BuildConfig.VERSION_NAME,
                        app = it,
                        update = update,
                        io = Dispatchers.IO,
                        onCheck = { graph.scope.launch { graph.updater.check() } },
                        onUpdate = { graph.scope.launch { graph.updater.update() } },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    /** What the app was opened for, when that is more than to be there. */
    private fun follow(intent: Intent) {
        if (intent.action == OPEN_GAME) graph.scope.launch { graph.app.await().showGame() }
        openLink(intent)
    }

    /** An invitation, of the camera or of anyone else. Not one that the list of recent apps brings back. */
    private fun openLink(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val link = intent.dataString ?: return
        graph.scope.launch { graph.app.await().invite(link) }
    }

    /** The system's icons are light on the night theme and dark on the day theme. */
    private fun drawBehindSystemBars(day: Boolean) {
        val bars = if (day) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }

    override fun onStart() {
        super.onStart()
        graph.scope.launch { graph.updater.start() }
    }

    override fun onResume() {
        super.onResume()
        graph.installer.confirmationClosed()
    }

    /**
     * Only while resumed: Android ignores an activity launched from the background, and every [onResume] after this
     * then means that the confirmation is gone.
     */
    private fun showInstallConfirmations() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                graph.installer.confirmation.filterNotNull().collect { intent ->
                    graph.installer.confirmationShown()
                    confirmInstall.launch(intent)
                }
            }
        }
    }

    companion object {
        /** A tap on a notification of the shared game. */
        const val OPEN_GAME = "orrery.app.OPEN_GAME"
    }
}
