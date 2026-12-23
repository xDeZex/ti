package orrery.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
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

class MainActivity : ComponentActivity() {
    private val graph get() = (application as App).graph

    private val confirmInstall = registerForActivityResult(StartActivityForResult()) {
        graph.installer.confirmationClosed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        showInstallConfirmations()

        val appName = applicationInfo.loadLabel(packageManager).toString()
        setContent {
            val app by produceState<AppState?>(null) { value = graph.app.await() }
            val update by graph.updater.state.collectAsState()
            OrreryTheme {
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

    override fun onStart() {
        super.onStart()
        graph.scope.launch { graph.updater.start() }
    }

    /** Only while started, because Android ignores an activity launched from the background. */
    private fun showInstallConfirmations() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.installer.confirmation.filterNotNull().collect { intent ->
                    graph.installer.confirmationShown()
                    confirmInstall.launch(intent)
                }
            }
        }
    }
}
