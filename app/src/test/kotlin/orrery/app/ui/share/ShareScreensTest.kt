package orrery.app.ui.share

import android.app.Application
import android.app.NotificationManager
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentDialog
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import orrery.app.AppState
import orrery.app.Claims
import orrery.app.Device
import orrery.app.FakeNearby
import orrery.app.FakeSharing
import orrery.app.HOSTING
import orrery.app.NearbyHost
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.tap
import orrery.app.tapDescribedAsShown
import orrery.app.typeOnPhone
import orrery.game.GameId
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.clock.countdown
import orrery.game.clock.setTimer
import orrery.game.round.endTurn
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ShareScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val sharing = FakeSharing()

    private fun show(app: AppState) = app.also { compose.setContent { Shell(it, sharing = sharing) } }

    private fun inGame(screen: Screen.InGame) = show(Device().start(game(seats = 3), screen))

    private fun becomes(state: SharingState) {
        compose.runOnIdle { sharing.state.value = state }
        compose.waitForIdle()
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun asked(vararg acts: String) = compose.runOnIdle { assertEquals(acts.toList(), sharing.asked) }

    private fun type(field: String, text: String) =
        compose.onNodeWithContentDescription(field).performScrollTo().performTextInput(text)

    @Test
    fun `the row in Tools says how the game stands`() {
        inGame(Screen.Tools)
        compose.onNodeWithText("Only on this device").performScrollTo().assertIsDisplayed()
        becomes(HOSTING)
        compose.onNodeWithText("Shared from here, 2 devices connected").assertExists()
        becomes(HOSTING.copy(guests = 1))
        compose.onNodeWithText("Shared from here, 1 device connected").assertExists()
        becomes(SharingState.Following(connected = false))
        compose.onNodeWithText("Joined to another device, not connected").assertExists()
    }

    @Test
    fun `a game is shared, and sharing is stopped`() {
        inGame(Screen.Devices)
        compose.onNodeWithText("Share this game").performClick()
        becomes(HOSTING)
        compose.onNodeWithText("K7QM-2XRP").assertIsDisplayed()
        compose.onNodeWithText("192.168.1.20:47800").assertIsDisplayed()
        compose.onNodeWithText("2 devices connected").assertIsDisplayed()
        compose.onNodeWithText("Share this game").assertDoesNotExist()
        compose.onNodeWithText("Disconnects the others until it is shared again").assertExists()
        compose.tap("Stop sharing")
        asked("host", "stop")
    }

    @Test
    fun `the bar's arrow closes the download's code and stays on Several devices`() {
        inGame(Screen.Devices)
        becomes(HOSTING)
        compose.tap("Orrery is not on their phone yet?")
        compose.tapDescribedAsShown("Back")
        compose.onNodeWithText("How to join").assertExists()
    }

    @Test
    fun `a follower is told of the connection and can leave, and stays where it is when it is back`() {
        val app = inGame(Screen.Devices)
        becomes(SharingState.Following(connected = false))
        compose.onNodeWithText("Not connected").assertIsDisplayed()
        becomes(SharingState.Following(connected = true))
        compose.onNodeWithText("Connected").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Screen.Devices, app.navigator.current) }
        compose.tap("Leave")
        compose.onNodeWithText("Taps here no longer reach the others", substring = true).assertIsDisplayed()
        button("Not now").performClick()
        asked()
        compose.tap("Leave")
        compose.onNode(hasText("Leave") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        asked("leave")
    }

    @Test
    fun `a follower that is cut off is told whether it connects again by itself`() {
        inGame(Screen.Devices)
        becomes(SharingState.Following(connected = false))
        compose.onNodeWithText("connects again by itself", substring = true).assertIsDisplayed()
        becomes(SharingState.Following(connected = false, trying = false))
        compose.onNodeWithText("connects again by itself", substring = true).assertDoesNotExist()
        compose.onNodeWithText("To connect again: Home, Join a game.", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a device takes the place of the host after a yes, from its screen and from where the game says it is cut off`() {
        val app = inGame(Screen.Devices)
        becomes(SharingState.Following(connected = true))
        compose.onNodeWithText("Host from here").assertDoesNotExist()
        becomes(SharingState.Following(connected = false, trying = false, canTakeOver = false))
        compose.onNodeWithText("Host from here").assertDoesNotExist()
        becomes(SharingState.Following(connected = false))
        compose.onNodeWithText("Host from here").assertDoesNotExist()
        becomes(SharingState.Following(connected = false, long = true))
        compose.tap("Host from here")
        button("Not now").performClick()
        asked()

        compose.runOnIdle {
            app.navigator.switchTo(Screen.Now)
            app.session.freeze("Not connected.")
        }
        button("Host from here").performClick()
        compose.onNodeWithText("takes the place of the one there", substring = true).assertIsDisplayed()
        compose.onNode(hasText("Host from here") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        asked("take over")
    }

    @Test
    fun `the question goes away when the host is back, and does not come again by itself`() {
        inGame(Screen.Devices)
        becomes(SharingState.Following(connected = false, long = true))
        compose.tap("Host from here")
        becomes(SharingState.Following(connected = true))
        compose.onNodeWithText("Host the game from here?").assertDoesNotExist()
        becomes(SharingState.Following(connected = false, long = true))
        compose.onNodeWithText("Host the game from here?").assertDoesNotExist()
    }

    @Test
    fun `where both games were played on the table says which one goes on, by a button`() {
        val app = inGame(Screen.Now)
        becomes(HOSTING.copy(parted = true))
        compose.runOnIdle {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        compose.onNodeWithText("Which game goes on?").assertIsDisplayed()
        asked()
        button("The one here").performClick()
        button("The one there").performClick()
        asked("settle here", "settle there")
        becomes(HOSTING)
        compose.onNodeWithText("Which game goes on?").assertDoesNotExist()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `whoever took over is asked once whether the time without a host counts`() {
        val device = Device()
        show(device.start(game(seats = 3)))
        device.clock.time += 5 * 60_000
        becomes(HOSTING.copy(lostAt = device.clock.time - 3 * 60_000))
        compose.onNodeWithText("Without a host for 3 min. Count that time?").assertIsDisplayed()
        button("Leave it out").performClick()
        compose.onNodeWithText("Undo: Left out 3 min").assertIsDisplayed()
        compose.onNodeWithText("Count that time?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the question about the time without a host goes away once somebody acts`() {
        val device = Device()
        val app = device.start(game(seats = 3))
        show(app)
        device.clock.time += 5 * 60_000
        becomes(HOSTING.copy(lostAt = device.clock.time - 3 * 60_000))
        compose.onNodeWithText("Count that time?", substring = true).assertIsDisplayed()
        compose.runOnIdle { app.session.perform { endTurn() } }
        compose.onNodeWithText("Count that time?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the time without a host left out is given back to the turn timer and the bank`() {
        val device = Device()
        val app = device.start(game(seats = 3) { act { setTimer(TimerRules.Default) } })
        show(app)
        device.clock.time += 14 * 60_000
        val lostAt = device.clock.time - 12 * 60_000
        becomes(HOSTING.copy(lostAt = lostAt))
        compose.runOnIdle { assertEquals(60_000L, app.session.state.value!!.game.countdown(device.clock.time)?.left) }
        button("Leave it out").performClick()
        compose.runOnIdle {
            val game = app.session.state.value!!.game
            assertEquals(3 * 60_000L, game.countdown(device.clock.time)?.allowance)
            assertEquals(10 * 60_000L, game.bank(ANNA, device.clock.time))
        }
    }

    @Test
    fun `a moment without a host is not worth a question`() {
        val device = Device()
        show(device.start(game(seats = 3)))
        device.clock.time += 5 * 60_000
        becomes(HOSTING.copy(lostAt = device.clock.time - 50_000))
        compose.onNodeWithText("Count that time?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a new code takes a yes, and a host without others says that it may be the one cut off`() {
        inGame(Screen.Devices)
        becomes(HOSTING.copy(guests = 0))
        compose.onNodeWithText("No device connected yet").assertIsDisplayed()
        becomes(HOSTING.copy(guests = 0, deserted = true))
        compose.onNodeWithText("cut off", substring = true).assertIsDisplayed()
        compose.tap("New code")
        compose.onNodeWithText("shut out", substring = true).assertIsDisplayed()
        compose.onNode(hasText("New code") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        asked("new code")
    }

    @Test
    fun `a follower that joins by hand is told why it came to nothing`() {
        val app = Device().start(game(seats = 3))
        app.navigator.home()
        show(app)
        compose.tap("Join a game")
        becomes(SharingState.Following(connected = false, problem = "The host does not answer."))
        compose.onNodeWithText("The host does not answer.").assertIsDisplayed()
    }

    @Test
    fun `a problem stands in words above the way to share`() {
        inGame(Screen.Devices)
        becomes(SharingState.Alone("No network."))
        compose.onNodeWithText("No network.").assertIsDisplayed()
        compose.onNodeWithText("Share this game").assertIsDisplayed()
    }

    @Test
    fun `joining takes an address and a code and keeps them on a problem`() {
        val device = Device()
        val app = device.start(game(seats = 3))
        app.navigator.home()
        show(app)
        compose.tap("Join a game")
        button("Join").assertIsNotEnabled()
        type("Address", " 192.168.1.20:47800 ")
        type("Code", "K7QM-2XRP")
        button("Join").assertIsEnabled().performClick()
        asked("join 192.168.1.20:47800 K7QM-2XRP")

        becomes(SharingState.Joining)
        compose.onNodeWithText("Joining…").assertIsDisplayed()
        button("Join").assertIsNotEnabled()

        becomes(SharingState.Alone("The host does not answer."))
        compose.onNodeWithText("The host does not answer.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Code").assertTextContains("K7QM-2XRP")
        button("Join").assertIsEnabled().performClick()
    }

    @Test
    fun `going back while joining gives it up`() {
        val app = Device().start()
        show(app)
        compose.tap("Join a game")
        becomes(SharingState.Joining)
        compose.onNodeWithContentDescription("Back").performClick()
        asked("cancel join")
        compose.runOnIdle { assertEquals(Screen.Home, app.navigator.current) }
    }

    /** The shared game is open, and Join a game is opened from Home. */
    private fun joiningFrom(state: SharingState): AppState {
        val app = Device().start(game(seats = 3))
        app.navigator.home()
        sharing.state.value = state
        show(app)
        compose.tap("Join a game")
        return app
    }

    private fun typeAndJoin(code: String = "K7QM-2XRP") {
        type("Address", "192.168.1.20:47800")
        type("Code", code)
        button("Join").performClick()
    }

    @Test
    fun `a follower that joins sees that it does, and going back gives it up`() {
        joiningFrom(SharingState.Following(connected = false))
        typeAndJoin()
        asked("join 192.168.1.20:47800 K7QM-2XRP")
        becomes(SharingState.Following(connected = false, joining = true))
        compose.onNodeWithText("Joining…").assertIsDisplayed()
        button("Join").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Back").performClick()
        asked("join 192.168.1.20:47800 K7QM-2XRP", "cancel join")
    }

    @Test
    fun `a host that joins another game is asked first`() {
        joiningFrom(HOSTING)
        typeAndJoin()
        compose.onNodeWithText("This device stops sharing its game", substring = true).assertIsDisplayed()
        button("Not now").performClick()
        asked()
        button("Join").performClick()
        button("Join the game").performClick()
        asked("stop", "join 192.168.1.20:47800 K7QM-2XRP")
    }

    @Test
    fun `what is no code ends nothing and says so`() {
        joiningFrom(HOSTING)
        typeAndJoin(code = "K7QM")
        compose.onNodeWithText("That is not a code", substring = true).assertIsDisplayed()
        button("Join the game").assertDoesNotExist()
        asked()
    }

    @Test
    fun `a connected device that joins another game is asked first, and does not leave its own for it`() {
        joiningFrom(SharingState.Following(connected = true))
        typeAndJoin()
        compose.onNodeWithText("the one joined before stays", substring = true).assertIsDisplayed()
        button("Join the game").performClick()
        asked("join 192.168.1.20:47800 K7QM-2XRP")
    }

    /** At Home, with the game opened last and another one. */
    private fun twoGames(): Pair<AppState, GameId> {
        val device = Device()
        val first = device.start(game(seats = 3) { points(BEN, 3) }).session.state.value!!.id
        device.clock.time += 60_000
        val app = device.start(game(seats = 4))
        app.navigator.home()
        return app to first
    }

    private fun openOther() =
        compose.onNode(hasText("Ben 3", substring = true) and hasClickAction()).performScrollTo().performClick()

    private fun open(app: AppState) = compose.runOnIdle { app.session.state.value?.id }

    @Test
    fun `a host that opens another game is asked first`() {
        val (app, first) = twoGames()
        val shared = open(app)
        sharing.state.value = HOSTING
        show(app)
        openOther()
        compose.onNodeWithText("Stop sharing for another game?").assertIsDisplayed()
        button("Not now").performClick()
        assertEquals(shared, open(app))
        openOther()
        button("Open the other game").performClick()
        assertEquals(first, open(app))
    }

    @Test
    fun `a host that goes back to its own game is asked nothing`() {
        val (app, _) = twoGames()
        sharing.state.value = HOSTING
        show(app)
        button("Continue").performClick()
        compose.runOnIdle { assertEquals(Screen.Now, app.navigator.current) }
    }

    @Test
    fun `without sharing another game opens at once`() {
        val (app, first) = twoGames()
        show(app)
        openOther()
        assertEquals(first, open(app))
    }

    @Test
    fun `a host that starts a new game is asked first`() {
        val (app, _) = twoGames()
        val shared = open(app)
        sharing.state.value = HOSTING
        show(app)
        button("New game").performClick()
        button("Start").performClick()
        button("Not now").performClick()
        assertEquals(shared, open(app))
        button("Start").performClick()
        button("Open the other game").performClick()
        compose.runOnIdle {
            assertEquals(Screen.Now, app.navigator.current)
            assertEquals(3, app.savedGames().size)
        }
    }

    /** In the archive. */
    private fun delete(row: String) {
        val menu = hasContentDescription("More: ", substring = true) and hasContentDescription(row, substring = true)
        compose.onNode(menu).performScrollTo().performClick()
        compose.onNodeWithText("Delete").performClick()
    }

    @Test
    fun `deleting the game that is hosted asks first`() {
        val (app, _) = twoGames()
        val shared = open(app)
        sharing.state.value = HOSTING
        show(app)
        compose.tap("All in the archive")
        delete("Dan 0")
        compose.onNodeWithText("Delete the shared game?").assertIsDisplayed()
        button("Not now").performClick()
        assertEquals(shared, open(app))
        delete("Dan 0")
        compose.onNode(hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals(null, app.session.state.value) }
    }

    @Test
    fun `a game whose sharing is being tried again counts as shared`() {
        val (app, first) = twoGames()
        val shared = open(app)
        sharing.state.value = SharingState.Alone(hosts = true)
        show(app)
        openOther()
        button("Not now").performClick()
        assertEquals(shared, open(app))
        compose.tap("All in the archive")
        delete("Dan 0")
        compose.onNodeWithText("Delete the shared game?").assertIsDisplayed()
        button("Not now").performClick()
        assertEquals(shared, open(app))
        compose.onNodeWithContentDescription("Back").performClick()
        openOther()
        button("Open the other game").performClick()
        assertEquals(first, open(app))
    }

    @Test
    fun `joining from a game whose sharing is being tried again asks first`() {
        joiningFrom(SharingState.Alone(hosts = true))
        typeAndJoin()
        compose.onNodeWithText("This device stops sharing its game", substring = true).assertIsDisplayed()
        button("Join the game").performClick()
        asked("stop", "join 192.168.1.20:47800 K7QM-2XRP")
    }

    @Test
    fun `whoever has no Orrery reads where to get it, and that no iPhone can join`() {
        inGame(Screen.Devices)
        becomes(HOSTING)
        compose.onNodeWithText("github.com/xDeZex/ti/releases/latest", substring = true).assertExists()
        compose.onNodeWithText("iPhones cannot join; this phone is enough", substring = true).assertExists()
    }

    @Test
    fun `deleting another game while hosting is not asked about`() {
        val (app, _) = twoGames()
        sharing.state.value = HOSTING
        show(app)
        compose.tap("All in the archive")
        delete("Ben 3")
        compose.onNodeWithText("Delete the shared game?").assertDoesNotExist()
        compose.onNodeWithText("Undo: deleted", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the addresses are looked at again for as long as they are shown`() {
        inGame(Screen.Devices)
        val before = compose.runOnIdle { sharing.refreshed }
        compose.mainClock.advanceTimeBy(7_000)
        compose.runOnIdle { assertTrue(sharing.refreshed in before + 2..before + 3, "${sharing.refreshed}") }
    }

    @Test
    fun `a device that may not notify says that it only calls while the app is open`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        sharing.claims.value = Claims(mine = setOf(BEN))
        sharing.state.value = HOSTING
        inGame(Screen.Devices)
        compose.onNodeWithText("only while Orrery is open", substring = true).performScrollTo().assertIsDisplayed()
        compose.tap("Allow notifications")
        val opened = shadowOf(context).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, opened.action)
        assertEquals(context.packageName, opened.getStringExtra(Settings.EXTRA_APP_PACKAGE))

        compose.runOnIdle { sharing.claims.value = Claims() }
        compose.onNodeWithText("Allow notifications").assertDoesNotExist()
    }

    @Test
    fun `one that may notify promises its calls`() {
        sharing.claims.value = Claims(mine = setOf(BEN))
        sharing.state.value = HOSTING
        inGame(Screen.Devices)
        compose.onNodeWithText("It says when it is their turn.", substring = true).assertExists()
        compose.onNodeWithText("Allow notifications").assertDoesNotExist()
    }

    @Test
    fun `a device that already follows can open Join a game without being sent back`() {
        val app = Device().start(game(seats = 3))
        app.navigator.home()
        sharing.state.value = SharingState.Following(connected = true)
        show(app)
        compose.tap("Join a game")
        compose.onNodeWithContentDescription("Address").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Screen.Join, app.navigator.current) }
    }

    private fun found(address: String) = NearbyHost(address, listOf(address), "t")

    private fun joinScreen(nearby: FakeNearby): AppState {
        val app = Device().start().apply { navigator.open(Screen.Join) }
        compose.setContent { Shell(app, sharing = sharing, nearby = nearby) }
        return app
    }

    @Test
    fun `a game found on the network fills in the address and asks for the code`() {
        joinScreen(FakeNearby(found("192.168.1.20:47800")))
        compose.onNodeWithText("A game on this network").performClick()
        compose.onNodeWithContentDescription("Address").assertTextContains("192.168.1.20:47800")
        compose.onNodeWithContentDescription("Code").assertIsFocused().performTextInput("K7QM-2XRP")
        button("Join").performClick()
        asked("join 192.168.1.20:47800 K7QM-2XRP")
    }

    @Test
    fun `a game found at several addresses is joined at whichever answers`() {
        joinScreen(FakeNearby(NearbyHost("h", listOf("192.168.1.20:47800", "10.0.0.2:47800"), "t")))
        compose.onNodeWithText("A game on this network").performClick()
        compose.onNodeWithContentDescription("Code").performTextInput("K7QM-2XRP")
        button("Join").performClick()
        asked("join 192.168.1.20:47800,10.0.0.2:47800 K7QM-2XRP")
    }

    @Test
    fun `several games are numbered, and with none it says that it looks`() {
        val nearby = FakeNearby()
        joinScreen(nearby)
        compose.onNodeWithText("On this network").assertIsDisplayed()
        compose.onNodeWithText("Looking for games on this Wi-Fi").assertIsDisplayed()
        compose.runOnIdle { nearby.hosts.value = listOf(found("192.168.1.20:47800"), found("192.168.1.21:47800")) }
        compose.onNodeWithText("Looking for games on this Wi-Fi").assertDoesNotExist()
        compose.onNodeWithText("Game 2 on this network").performClick()
        compose.onNodeWithContentDescription("Address").assertTextContains("192.168.1.21:47800")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet is not told to point this phone's camera`() {
        joinScreen(FakeNearby())
        compose.onNodeWithText("point this tablet's camera", substring = true).assertExists()
    }

    @Test
    fun `the network is searched only while Join a game is open`() {
        val nearby = FakeNearby()
        val app = joinScreen(nearby)
        compose.runOnIdle {
            assertEquals(1, nearby.searches)
            app.navigator.back()
        }
        compose.runOnIdle { assertEquals(0, nearby.searches) }
    }

    @Test
    fun `why joining came to nothing stands above Join, with the keyboard put away`() {
        val device = Device()
        val app = device.start(game(seats = 3))
        app.navigator.home()
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Shell(app, sharing = sharing)
        }
        compose.tap("Join a game")
        type("Address", "192.168.1.20:47800")
        compose.onNodeWithContentDescription("Code").performScrollTo().performClick()
        type("Code", "K7QM-2XRP")
        compose.runOnIdle { view.typeOnPhone() }
        compose.onNodeWithContentDescription("Code").performImeAction()
        compose.onNodeWithContentDescription("Code").assertIsNotFocused()

        becomes(SharingState.Alone("No device answers."))
        val why = compose.onNodeWithText("No device answers.").assertIsDisplayed()
        // In the dock, so no scrolling can hide it.
        why.assert(!hasAnyAncestor(hasScrollAction()))
        val problem = why.fetchSemanticsNode().boundsInRoot
        assertTrue(problem.bottom <= button("Join").fetchSemanticsNode().boundsInRoot.top)
    }
}
