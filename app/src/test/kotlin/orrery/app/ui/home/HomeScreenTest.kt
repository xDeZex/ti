package orrery.app.ui.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineDispatcher
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.FakeSharing
import orrery.app.HOSTING
import orrery.app.PHONE
import orrery.app.SMALL_PHONE
import orrery.app.SharingState
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.app.ui.design.Brass
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.game.score.adjustPoints
import orrery.game.setup.renameSeat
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
    fun `until the games are read, no way to start is offered that they would push aside`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        val app = device.start()
        val reads = ArrayDeque<Runnable>()
        val held = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                reads += block
            }
        }
        compose.setContent { Shell(app, io = held) }
        compose.onNodeWithText("Orrery").assertIsDisplayed()
        compose.onNodeWithText("New game").assertDoesNotExist()
        compose.onNodeWithText("Join a game").assertDoesNotExist()

        compose.runOnIdle { while (reads.isNotEmpty()) reads.removeFirst().run() }
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("New game").assertIsDisplayed()
    }

    @Test
    fun `a running game is opened by Continue`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben 4").assertIsDisplayed()
        compose.onNodeWithText("Anna's turn").assertIsDisplayed()
        compose.onNodeWithText("Last played ", substring = true).assertIsDisplayed()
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
        compose.assertScreenRules()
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
        compose.assertScreenRules()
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
        compose.assertScreenRules()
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

        // The one to continue and the three below it say when they were played.
        compose.onAllNodesWithText("Last played ", substring = true).assertCountEquals(4)

        val tops = listOf("Other games", "Ben 3, Anna 0, Cleo 0", "Ben 2, Anna 0, Cleo 0", "Ben 1, Anna 0, Cleo 0")
            .map { compose.onNodeWithText(it, substring = true).fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Ben won, round 1").assertDoesNotExist()
        compose.onNodeWithText("All in the archive").assertExists()
    }

    @Test
    fun `the game to continue says how it is shared, and says nothing once it is not`() {
        val app = Device().start(game(seats = 3)).apply { navigator.home() }
        val sharing = FakeSharing()
        compose.setContent { Shell(app, sharing = sharing) }
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Shared from here", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Joined to another device", substring = true).assertDoesNotExist()
        val states = listOf(
            HOSTING.copy(guests = 0) to "Shared from here, nobody connected",
            HOSTING.copy(guests = 1) to "Shared from here, 1 device connected",
            HOSTING to "Shared from here, 2 devices connected",
            HOSTING.copy(addresses = emptyList(), guests = 0) to "Shared from here, but nobody can join now",
            SharingState.Alone(hosts = true) to "Shared from here, but nobody can join now",
            SharingState.Following(connected = true) to "Joined to another device",
            SharingState.Following(connected = false) to "Joined to another device, not connected",
        )
        for ((state, words) in states) {
            sharing.state.value = state
            compose.onNodeWithText(words).assertIsDisplayed()
            compose.onNodeWithText("Continue").assertInReach().assert(hasStateDescription(words))
        }
        sharing.state.value = SharingState.Alone("The other device has stopped sharing.")
        compose.onNodeWithText("Shared from here", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Joined to another device", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Continue").assert(!SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
    }

    @Test
    fun `from Home sharing is stopped in two taps`() {
        val app = Device().start(game(seats = 3)).apply { navigator.home() }
        val sharing = FakeSharing(HOSTING)
        compose.setContent { Shell(app, sharing = sharing) }
        compose.onNodeWithText("Shared from here", substring = true).performClick()
        compose.onNodeWithText("Stop sharing").performScrollTo().performClick()
        assertEquals(listOf("stop"), sharing.asked)
        compose.runOnIdle { app.navigator.back() }
        compose.onNodeWithText("Continue").assertIsDisplayed()
    }

    @Test
    fun `a shared game says so in the list too, also when others were played later`() {
        val device = Device()
        val shared = device.start(game(seats = 3) { endGame(BEN) }).session.state.value!!.id
        repeat(4) {
            device.clock.time += 60_000
            device.start(game(seats = 3) { points(BEN, it) }).navigator.home()
        }
        device.clock.time += 60_000
        val app = device.start().apply {
            openGame(shared)
            navigator.home()
        }
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING)) }
        val words = "Shared from here, 2 devices connected"
        compose.onNodeWithText("Ben won, round 1").performScrollTo().assert(hasStateDescription(words))
        compose.onNodeWithText("Continue").assert(!hasStateDescription(words))
        compose.onNodeWithText(words).performScrollTo().performClick()
        compose.onNodeWithText("Stop sharing").assertExists()
        assertEquals(shared, app.session.state.value?.id)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
    @Config(qualifiers = SMALL_PHONE, fontScale = 2f)
    fun `how the game is shared is not cut off with large text and long names`() {
        val long = game(seats = 6) { act { renameSeat(BEN, "Maximiliana Alexandrina von") } }
        val app = Device().start(long).apply { navigator.home() }
        compose.setContent { Shell(app, sharing = FakeSharing(HOSTING)) }
        val line = compose.onNodeWithText("Shared from here", substring = true, useUnmergedTree = true)
        line.performScrollTo().assertIsDisplayed()
        val laid = mutableListOf<TextLayoutResult>()
        line.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
        assertEquals(false, laid.single().hasVisualOverflow)
        compose.assertScreenRules()
    }

    @Test
    fun `before the first game nothing is called other games`() {
        compose.setContent { Shell(Device().start()) }
        compose.onNodeWithText("Saved games").assertExists()
        compose.onNodeWithText("Other games").assertDoesNotExist()
        compose.onNodeWithText("All in the archive").assertExists()
    }

    @Test
    fun `with nothing to continue no game is called another`() {
        val device = Device()
        device.start(game(seats = 3) { endGame(BEN) }).navigator.home()
        compose.setContent { Shell(device.start()) }
        compose.onNodeWithText("Ben won, round 1").assertExists()
        compose.onNodeWithText("Saved games").assertExists()
        compose.onNodeWithText("Other games").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows an update without scrolling`() {
        val device = Device()
        device.start(game(seats = 3) { points(BEN, 4) }).navigator.home()
        compose.setContent { Shell(device.start(), UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").assertInReach()
    }

    @Test
    fun `the update badge leads to About`() {
        val app = Device().start()
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
        compose.onNodeWithText("Update available: 0.57").performScrollTo().performClick()
        compose.onNodeWithText("Update to 0.57").assertIsDisplayed()
    }
}
