package orrery.app.ui.home

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import orrery.app.assertGrouped
import orrery.app.assertInReach
import orrery.app.assertOneBrass
import orrery.app.ui.design.Brass
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.game.score.adjustPoints
import orrery.testkit.BEN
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
        compose.onNodeWithText("Version 0.56").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Update available", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a running game is opened by Continue`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4").assertIsDisplayed()
        compose.onNodeWithText("Anna's turn").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("End turn").assertIsDisplayed()
    }

    @Test
    fun `with a running game the only brass is Continue, which opens the one played last`() {
        val device = Device()
        val first = device.start(game(seats = 3) { points(BEN, 4) })
        val id = first.session.state.value!!.id
        first.navigator.home()
        // A later time, or the second game would get the first one's id.
        device.clock.time += 60_000
        device.start(game(seats = 3) { points(BEN, 2) }).navigator.home()
        // The older game is played again.
        device.clock.time += 60_000
        device.start().run {
            openGame(id)
            session.perform { adjustPoints(BEN, 1) }
            navigator.home()
        }
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Continue").assertInReach()
        compose.onNodeWithText("New game").assertInReach()
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.onNode(SemanticsMatcher.keyIsDefined(Brass)).assertTextEquals("Continue")
        compose.onNodeWithText("Continue").performClick()
        compose.runOnIdle { assertEquals(id, app.session.state.value?.id) }
    }

    @Test
    fun `without a running game the only brass is New game`() {
        val device = Device()
        device.start(game(seats = 3) { endGame(BEN) }).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Continue").assertDoesNotExist()
        compose.onNodeWithText("Ben won, round 1").assertExists()
        compose.onNodeWithText("New game").assertInReach()
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.onNode(SemanticsMatcher.keyIsDefined(Brass)).assertTextEquals("New game")
    }

    @Test
    fun `an unreadable game is listed and cannot be opened`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4").assertIsDisplayed()
        compose.onNodeWithText("Unreadable game").performScrollTo().assertHasNoClickAction()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }

    @Test
    fun `a damaged game carries no winner's mark`() {
        val device = Device()
        device.start(game(seats = 3) { endGame(BEN) }).navigator.home()
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }
        fun left(text: String) =
            compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        // The mark has no words; it would push the title to the right of a row without one.
        assertEquals(left("All in the archive"), left("Partly unreadable, round 1"))
    }

    @Test
    fun `a start after a crash says so at home, until a game is opened`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) })
        val app = device.start(crashedAt = 1_000)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("stopped unexpectedly", substring = true).assertIsDisplayed()
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.onNode(SemanticsMatcher.keyIsDefined(Brass)).assertTextEquals("Continue")
        compose.onNodeWithText("Continue").assertInReach()
        compose.onNodeWithText("New game").assertInReach()
        compose.onNodeWithText("Continue").performClick()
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
        compose.onNodeWithText("Ben 4").assertIsDisplayed()
        fails = true
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Continue").assertDoesNotExist()
        compose.onNodeWithText("Unreadable game").performScrollTo().assertHasNoClickAction()
    }

    @Test
    fun `other running games are listed before finished ones, three in all`() {
        val device = Device()
        val scripts = listOf(
            game(seats = 3) { endGame(BEN) },
            game(seats = 3) { points(BEN, 1) },
            game(seats = 3) { points(BEN, 2) },
            game(seats = 3) { points(BEN, 3) },
            game(seats = 3) { points(BEN, 4) },
        )
        scripts.forEach {
            device.start(it).navigator.home()
            device.clock.time += 60_000
        }
        val app = device.start()
        compose.setContent { Shell(app) }

        val tops = listOf("Other games", "Ben 3, Anna 0, Cleo 0", "Ben 2, Anna 0, Cleo 0", "Ben 1, Anna 0, Cleo 0")
            .map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Ben won, round 1").assertDoesNotExist()
        compose.onNodeWithText("All in the archive").assertExists()
    }

    @Test
    fun `the update badge leads to About`() {
        val app = Device().start()
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").performScrollTo().performClick()
        compose.onNodeWithText("Update to 0.57").assertIsDisplayed()
    }
}
