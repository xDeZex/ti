package orrery.app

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
}
