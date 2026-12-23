package orrery.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import orrery.app.ui.about.AboutScreen
import orrery.app.ui.home.HomeScreen
import orrery.app.update.UpdateState
import orrery.catalog.Catalog

sealed interface Screen {
    data object Home : Screen
    data object About : Screen
}

/** The whole app below the theme. [catalog] is null until it has loaded. */
@Composable
fun OrreryApp(
    appName: String,
    versionName: String,
    catalog: Catalog?,
    update: UpdateState,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    // Not removeLast(): with JDK 21 that compiles to a List method Android has only since API 35.
    val back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1) { back() }

    when (stack.last()) {
        Screen.Home -> HomeScreen(
            appName = appName,
            versionName = versionName,
            strategyCards = catalog?.strategyCards.orEmpty().filter { it.current },
            newVersion = update.release?.versionName,
            onAbout = { stack.add(Screen.About) },
        )

        Screen.About -> AboutScreen(
            appName = appName,
            versionName = versionName,
            update = update,
            onCheck = onCheck,
            onUpdate = onUpdate,
            onBack = { back() },
        )
    }
}
