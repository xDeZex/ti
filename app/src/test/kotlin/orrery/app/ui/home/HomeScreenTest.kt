package orrery.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.testkit.BEN
import orrery.testkit.FakeClock
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows the name and the version`() {
        val app = Device().start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Orrery").assertIsDisplayed()
        compose.onNodeWithText("Version 0.56").assertIsDisplayed()
        compose.onNodeWithText("Update available", substring = true).assertDoesNotExist()
    }

    @Test
    fun `opens a saved game`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").performClick()
        compose.onNodeWithText("End turn").assertIsDisplayed()
    }

    @Test
    fun `an unreadable game is listed and cannot be opened`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertIsDisplayed()
        compose.onNodeWithText("Unreadable game").assertIsNotEnabled().performClick()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }

    @Test
    fun `a start after a crash says so at home, until a game is opened`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) })
        val app = device.start(crashedAt = 1_000)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("stopped unexpectedly", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").performClick()
        compose.runOnIdle { app.navigator.home() }
        compose.onNodeWithText("stopped unexpectedly", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a game that fails to open turns up as damaged`() {
        val device = Device()
        val id = device.start(game(seats = 3) { points(BEN, 4) }).session.state.value!!.id
        var fails = false
        val failing = device.failing(id)
        val files = object : ForwardingFileSystem(device.fileSystem) {
            override fun source(file: Path): Source = if (fails) failing.source(file) else super.source(file)
        }
        device.start().navigator.home()
        val app = device.start(games = files)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertIsDisplayed()
        fails = true
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").performClick()
        compose.onNodeWithText("Damaged games").assertIsDisplayed()
        compose.onNodeWithText("Unreadable game").assertIsNotEnabled()
    }

    @Test
    fun `running and finished games are listed apart, running first`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        (device.start().clock as FakeClock).time += 60_000
        val finished = game(seats = 3) {
            points(BEN, 10)
            endGame(BEN)
        }
        device.start(finished).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }

        val tops = listOf("Running games", "Ben 4, Anna 0, Cleo 0", "Finished games", "Round 1, Ben won")
            .map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun `the update badge leads to About`() {
        val app = Device().start()
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").performClick()
        compose.onNodeWithText("Update to 0.57").assertIsDisplayed()
    }
}
