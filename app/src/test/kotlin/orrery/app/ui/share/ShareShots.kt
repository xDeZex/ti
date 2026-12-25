package orrery.app.ui.share

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.FakeNearby
import orrery.app.FakeSharing
import orrery.app.HOSTING
import orrery.app.NearbyHost
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.app.tap
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun hostingPhone() = hosting("share-hosting-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun hostingTablet() = hosting("share-hosting-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun joinPhone() = join("join-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun joinTablet() = join("join-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun joinFoundPhone() = found("join-found-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun joinFoundTablet() = found("join-found-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun downloadPhone() = download("share-download-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun downloadTablet() = download("share-download-tablet")

    private fun download(name: String) {
        val app = Device().start(game(seats = 3), Screen.Devices)
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING)) }
        compose.tap("Orrery is not on their phone yet?")
        compose.shoot(name)
    }

    private fun found(name: String) {
        val app = Device().start().apply { navigator.open(Screen.Join) }
        val hosts = listOf("192.168.1.20:47800", "192.168.1.21:47800").map { NearbyHost(it, listOf(it), "t") }
        compose.setContent { Shell(app, sharing = FakeSharing(), nearby = FakeNearby(*hosts.toTypedArray())) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun invitedPhone() = invited("invitation-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun invitedTablet() = invited("invitation-tablet")

    /** The longest it gets: four addresses, and something that joining ends. */
    private fun invited(name: String) {
        val app = Device().start(game(seats = 3))
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING)) }
        val addresses = (20..23).joinToString(",") { "192.168.1.$it:47800" }
        compose.runOnIdle { app.invite("orrery://join/1/K7QM2XRP/$addresses") }
        compose.shoot(name, compose.onNode(isDialog()))
    }

    /** The words are the longest of the sharing's questions. */
    @Test
    @Config(qualifiers = PHONE)
    fun partedPhone() {
        val app = Device().start(game(seats = 3))
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING.copy(parted = true))) }
        compose.shoot("share-which-game-phone", compose.onNode(isDialog()))
    }

    private fun hosting(name: String) {
        val app = Device().start(game(seats = 3), Screen.Devices)
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING)) }
        compose.shoot(name)
    }

    private fun join(name: String) {
        val app = Device().start().apply { navigator.open(Screen.Join) }
        compose.setContent { Shell(app, sharing = FakeSharing()) }
        compose.onNodeWithContentDescription("Code").performTextInput("K7QM-2XRP")
        compose.onNodeWithContentDescription("Address").performTextInput("192.168.1.20:47800")
        compose.shoot(name)
    }
}
