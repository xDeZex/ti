package orrery.app.ui.archive

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import okio.Path.Companion.toPath
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.sink
import okio.source
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Picker
import orrery.app.Screen
import orrery.app.Shell
import orrery.game.GrantId
import orrery.game.event.VpGranted
import orrery.game.log.Act
import orrery.game.score.VpSource
import orrery.store.GameFiles
import orrery.testkit.ANNA

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class ArchiveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val picker = Picker()

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun export(title: String) = compose
        .onNodeWithContentDescription("Export $title", substring = true)
        .performScrollTo()
        .performClick()

    private fun files(device: Device) = GameFiles(device.fileSystem, "/files/games".toPath())

    @Test
    fun `lists running, finished and unreadable games, the newest first`() {
        val device = Device()
        val app = device.start()
        app.save(running)
        app.save(finished)
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        compose.show(app, picker)
        tap("Archive")

        val unreadable = compose.onNodeWithText("Unreadable game").assertIsNotEnabled()
        val won = compose.onNodeWithText("Finished in round 1, Ben won")
        val open = compose.onNodeWithText("Round 1")
        compose.onNodeWithText("Ben 10, Anna 0, Cleo 0").assertExists()
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertExists()
        compose.onAllNodesWithText("Last played 15 Jan 2027", substring = true).assertCountEquals(2)
        val tops = listOf(unreadable, won, open).map { it.fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun `without games it says so`() {
        compose.show(Device().start(), picker)
        tap("Archive")
        compose.onNodeWithText("No saved games.").assertIsDisplayed()
    }

    @Test
    fun `a game opens from the list`() {
        val app = Device().start()
        app.save(running)
        compose.show(app, picker)
        tap("Archive")
        tap("Ben 4, Anna 0, Cleo 0")
        compose.onNodeWithText("End turn").assertIsDisplayed()
    }

    private fun delete(title: String) = compose
        .onNodeWithContentDescription("Delete $title", substring = true)
        .performScrollTo()
        .performClick()

    @Test
    fun `a deleted game is named and comes back, also after leaving the screen`() {
        val app = Device().start()
        app.save(running)
        app.save(finished)
        compose.show(app, picker)
        tap("Archive")
        delete("Round 1")

        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertDoesNotExist()
        compose.onNodeWithText("Ben 10, Anna 0, Cleo 0").assertExists()
        tap("Back")
        tap("Archive")
        compose.onNodeWithText("Undo: deleted Round 1. Ben 4, Anna 0, Cleo 0").assertIsDisplayed().performClick()

        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertExists()
        compose.onNodeWithText("Undo:", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the statistics follow a delete and its undo`() {
        val app = Device().start()
        app.save(running)
        app.save(finished)
        compose.show(app, picker)
        tap("Archive")
        compose.onNodeWithText("1 finished, 1 running").assertExists()
        compose.onNodeWithText("Ben: 1 win in 1 game").assertExists()

        delete("Finished")
        compose.onNodeWithText("0 finished, 1 running").assertExists()
        compose.onNodeWithText("Ben: 1 win in 1 game").assertDoesNotExist()

        compose.onNodeWithText("Undo: deleted Finished in round 1, Ben won. Ben 10, Anna 0, Cleo 0").performClick()
        compose.onNodeWithText("1 finished, 1 running").assertExists()
    }

    @Test
    fun `a game with a line this app cannot read is shown as such and claims no winner`() {
        val device = Device()
        device.start().save(finished)
        device.damageOpenGame()
        compose.show(device.start().also { it.navigator.home() }, picker)

        compose.onNodeWithText("Damaged games").assertExists()
        compose.onNodeWithText("Finished games").assertDoesNotExist()
        compose.onNodeWithText("Partly unreadable, round 1").assertExists()
        tap("Archive")
        compose.onNodeWithText("Partly unreadable, round 1").assertExists()
        compose.onNodeWithText("1 damaged game is not counted.").assertExists()
        compose.onNodeWithText("won", substring = true).assertDoesNotExist()
    }

    @Test
    fun `all games go into one file, the unreadable one left out and said`() {
        val device = Device()
        val app = device.start()
        app.save(running)
        app.save(finished)
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        compose.show(app, picker)
        tap("Archive")
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        tap("Export all games")

        compose.onNodeWithText("2 games exported. 1 unreadable game was left out.").assertIsDisplayed()
        val fresh = GameFiles(FakeFileSystem(), "/elsewhere".toPath())
        val added = document.source().buffer().use(fresh::import).added
        assertEquals(2, added.size)
        added.forEach { assertEquals(files(device).load(it).log, fresh.load(it).log) }
    }

    @Test
    fun `one exported game is imported on a fresh device with an equal log`() {
        val old = Device()
        val app = old.start()
        app.save(running)
        app.save(finished)
        val fresh = Device()
        var shown by mutableStateOf(app)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                key(shown) { Shell(shown) }
            }
        }
        tap("Archive")
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        export("Round 1")

        shown = fresh.start().also { it.navigator.open(Screen.Archive) }
        compose.onNodeWithText("No saved games.").assertIsDisplayed()
        tap("Import games")

        compose.onNodeWithText("1 game imported.").assertIsDisplayed()
        compose.onNodeWithText("0 finished, 1 running").assertExists()
        compose.onNodeWithText("Ben 4, Anna 0, Cleo 0").assertExists()
        compose.onNodeWithText("Finished", substring = true).assertDoesNotExist()
        val id = files(fresh).ids().single()
        assertEquals(files(old).load(id).log, files(fresh).load(id).log)
    }

    @Test
    fun `a longer copy in an imported file is described and taken with one tap`() {
        val device = Device()
        val app = device.start()
        app.save(running)
        compose.show(app, picker)
        tap("Archive")
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        export("Round 1")
        // What another device made of the game since: one point more for Anna.
        val longer = GameFiles(FakeFileSystem(), "/elsewhere".toPath())
        val id = document.source().buffer().use(longer::import).added.single()
        longer.append(id, Act(device.clock.time + 1, listOf(VpGranted(GrantId(9), ANNA, VpSource.Custodians, 1))))
        document.sink().buffer().use { longer.export(listOf(id), it) }

        tap("Import games")
        compose.onNodeWithText("In the file: Round 1. Ben 4, Anna 1, Cleo 0", substring = true).assertExists()
        compose.onNodeWithText("Replace with longer copy").performScrollTo().performClick()

        compose.onNodeWithText("Replaced with the longer copy.").assertExists()
        compose.onNodeWithText("Longer copy in the file").assertDoesNotExist()
        compose.onNodeWithText("Ben 4, Anna 1, Cleo 0").assertExists()
    }

    @Test
    fun `a game that cannot be exported is reported`() {
        val device = Device()
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        compose.show(device.start(), picker)
        tap("Archive")
        picker.pick(folder.newFile("games.orrery"))
        export("Unreadable game")
        compose.onNodeWithText("Not exported", substring = true).assertIsDisplayed()
    }
}
