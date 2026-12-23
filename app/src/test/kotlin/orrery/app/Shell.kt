package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import orrery.app.ui.design.OrreryTheme
import orrery.app.update.UpdateState
import orrery.catalog.Catalog
import orrery.catalog.StrategyCard
import orrery.catalog.StrategyCardId

const val PHONE = "w411dp-h914dp-port-420dpi"
const val TABLET = "w1280dp-h800dp-land-hdpi"

val catalog = Catalog(
    strategyCards = listOf(
        StrategyCard(StrategyCardId("trade"), "Trade", initiative = 5, set = "base", current = true),
        StrategyCard(StrategyCardId("old-warfare"), "Old Warfare", initiative = 6, set = "base", current = false),
        StrategyCard(StrategyCardId("warfare"), "Warfare", initiative = 6, set = "te", current = true),
    ),
)

/** The app as the activity shows it, in a fixed state. */
@Composable
fun Shell(
    update: UpdateState = UpdateState.Idle,
    catalog: Catalog? = orrery.app.catalog,
    onCheck: () -> Unit = {},
    onUpdate: () -> Unit = {},
) {
    OrreryTheme { OrreryApp("Orrery", "0.56", catalog, update, onCheck, onUpdate) }
}

fun ComposeContentTestRule.shoot(name: String) = onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
