package orrery.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import orrery.app.platform.secureRandom
import orrery.store.MembershipFile
import orrery.store.Role
import orrery.testkit.game

/** The screens of a game that this device shares and, after a restart, cannot listen for. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FailingHostScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val device = Device()
    private var process = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var network = Loopback()
    private val io = Held()

    /** Once [holds], work waits until the test runs it. */
    private class Held : CoroutineDispatcher() {
        @Volatile
        var holds = false
        val waiting = LinkedBlockingQueue<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (holds) waiting += block else Dispatchers.IO.dispatch(context, block)
        }
    }

    /** What goes on trying would do so into the tests after this one. */
    @After
    fun end() {
        process.cancel()
        network.die()
    }

    private fun start(deaf: Int): AppState {
        network = Loopback().also { it.deaf.set(deaf) }
        process = CoroutineScope(Dispatchers.Main + SupervisorJob())
        val means = SharingMeans(
            process,
            io,
            network,
            ::secureRandom,
            soon = 20.milliseconds,
            late = 200.milliseconds,
        )
        return device.start(means = means).also { app -> process.launch { app.sharing.whileSeen() } }
    }

    private fun until(holds: () -> Boolean) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        holds()
    }

    private fun failing(screen: Screen.InGame): AppState {
        val first = start(deaf = 0)
        compose.runOnUiThread {
            first.startGame(game(seats = 3).log.liveActs.first().events)
            first.sharing.host()
        }
        until { first.sharing.state.value is SharingState.Hosting }
        process.cancel()
        network.die()
        val app = start(deaf = 1_000_000)
        until { app.session.state.value?.problem != null }
        compose.setContent { Shell(app) }
        compose.runOnUiThread { app.navigator.open(screen) }
        compose.waitForIdle()
        return app
    }

    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun `Seats does not offer to set up again a game that is shared and reaches nobody`() {
        failing(Screen.Seats)
        assertEquals(0, count("Back to setup"))
    }

    @Test
    fun `sharing that reaches nobody can be stopped, and then stays stopped`() {
        val app = failing(Screen.Devices)
        compose.tap("Stop sharing")
        network.deaf.set(0)
        compose.waitForIdle()

        val role = MembershipFile(device.fileSystem, SHARING).of(app.session.state.value!!.id).role
        assertEquals(Role.None, role)
        assertNull(app.session.state.value!!.problem)
        assertEquals(0, count("Stop sharing"))
        compose.runOnUiThread { app.navigator.switchTo(Screen.Seats) }
        compose.waitForIdle()
        assertEquals(1, count("Back to setup"))
    }

    @Test
    fun `an attempt that fails while sharing is stopped says nothing more`() {
        val app = failing(Screen.Devices)
        io.holds = true
        until {
            // The next attempt comes after a wait, for which the looper's clock has to go on.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            io.waiting.isNotEmpty()
        }
        // It has failed, and what it has to say is still on its way to the main thread.
        io.waiting.remove().run()
        app.sharing.stop()
        compose.waitForIdle()

        assertNull(app.session.state.value!!.problem)
        assertEquals(SharingState.Alone(), app.sharing.state.value)
    }
}
