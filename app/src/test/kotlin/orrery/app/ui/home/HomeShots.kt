package orrery.app.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.catalog.Catalog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("home-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("home-tablet")

    private fun shoot(name: String) {
        val catalog = Catalog.load()
        compose.setContent { Shell(UpdateState.Available(release(57)), catalog) }
        compose.shoot(name)
    }
}
