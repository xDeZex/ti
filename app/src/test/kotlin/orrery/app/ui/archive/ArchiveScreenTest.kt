package orrery.app.ui.archive

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
import orrery.app.AppState
import orrery.app.Archive
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Picker
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.tap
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

    private fun menu(title: String) = compose
        .onNodeWithContentDescription("More: $title", substring = true)
        .performScrollTo()
        .performClick()

    private fun act(title: String, act: String) {
        menu(title)
        compose.onNodeWithText(act).performClick()
    }

    private fun export(title: String) = act(title, "Export")

    /** The archive, without the way to it over Home. */
    private fun open(app: AppState) {
        compose.runOnIdle { app.navigator.open(Screen.Archive) }
    }

    private fun showArchive(app: AppState) {
        app.navigator.open(Screen.Archive)
        compose.show(app, picker)
    }

    private fun says(text: String) = compose.onNodeWithText(text, substring = true)

    private fun files(device: Device) = GameFiles(device.fileSystem, "/files/games".toPath())

    @Test
    fun `lists running, finished and unreadable games, the newest first`() {
        val device = Device()
        val app = device.start()
        app.save(running)
        app.save(finished)
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        showArchive(app)

        val unreadable = compose.onNodeWithText("Unreadable game").assertHasNoClickAction()
        compose.onNodeWithContentDescription("More: Unreadable game").assertExists()
        val won = compose.onNodeWithText("Finished in round 1, Ben won")
        val open = compose.onNodeWithText("Round 1")
        says("Ben 10, Anna 0, Cleo 0").assertExists()
        says("Ben 4, Anna 0, Cleo 0").assertExists()
        compose.onAllNodesWithText("Last played 15 Jan 2027", substring = true).assertCountEquals(2)
        val tops = listOf(unreadable, won, open).map { it.fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
    }

    @Test
    fun `the row that exports all games stays whole under what it says`() {
        val app = Device().start()
        repeat(3) { app.save(finished) }
        picker.pick(folder.newFile("games.orrery"))
        showArchive(app)
        compose.onNodeWithText("Export all games").performScrollTo().performClick()
        says("3 games exported.").assertIsDisplayed()
        compose.onNodeWithText("Export all games").assertWhole()
    }

    @Test
    fun `without games it says so`() {
        showArchive(Device().start())
        compose.onNodeWithText("No saved games.").assertIsDisplayed()
    }

    @Test
    fun `a game opens from the list`() {
        val app = Device().start()
        app.save(running)
        showArchive(app)
        says("Ben 4, Anna 0, Cleo 0").performScrollTo().performClick()
        compose.onNodeWithText("End turn").assertIsDisplayed()
    }

    private fun delete(title: String) = act(title, "Delete")

    @Test
    fun `a deleted game is named and comes back, also after leaving the screen`() {
        val app = Device().start()
        app.save(running)
        app.save(finished)
        showArchive(app)
        delete("Round 1")

        compose.onNodeWithText("Round 1").assertDoesNotExist()
        says("Ben 10, Anna 0, Cleo 0").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        open(app)
        compose.onNodeWithText("Undo: deleted Round 1. Ben 4, Anna 0, Cleo 0").assertIsDisplayed().performClick()

        compose.onNodeWithText("Round 1").assertExists()
        compose.onNodeWithText("Undo:", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a delete can still be undone after a restart`() {
        val device = Device()
        val before = device.start()
        before.save(running)
        runBlocking { before.delete(before.savedGames().single().id, Dispatchers.Unconfined) }
        showArchive(device.start())

        compose.onNodeWithText("Undo: deleted Round 1. Ben 4, Anna 0, Cleo 0").performClick()

        compose.onNodeWithText("Round 1").assertExists()
    }

    @Test
    fun `the statistics follow a delete and its undo`() {
        val app = Device().start()
        app.save(running)
        app.save(finished)
        showArchive(app)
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
        showArchive(device.start())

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
        showArchive(app)
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        compose.tap("Export all games")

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
        open(app)
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        export("Round 1")

        shown = fresh.start().also { it.navigator.open(Screen.Archive) }
        compose.onNodeWithText("No saved games.").assertIsDisplayed()
        compose.tap("Import games")

        compose.onNodeWithText("1 game imported.").assertIsDisplayed()
        compose.onNodeWithText("0 finished, 1 running").assertExists()
        says("Ben 4, Anna 0, Cleo 0").assertExists()
        compose.onNodeWithText("Finished", substring = true).assertDoesNotExist()
        val id = files(fresh).ids().single()
        assertEquals(files(old).load(id).log, files(fresh).load(id).log)
    }

    @Test
    fun `a longer copy in an imported file is described and taken with one tap`() {
        val device = Device()
        val app = device.start()
        app.save(running)
        showArchive(app)
        val document = folder.newFile("games.orrery")
        picker.pick(document)
        export("Round 1")
        // What another device made of the game since: one point more for Anna.
        val longer = GameFiles(FakeFileSystem(), "/elsewhere".toPath())
        val id = document.source().buffer().use(longer::import).added.single()
        longer.append(id, Act(device.clock.time + 1, listOf(VpGranted(GrantId(9), ANNA, VpSource.Custodians, 1))))
        document.sink().buffer().use { longer.export(listOf(id), it) }

        compose.tap("Import games")
        compose.onNodeWithText("In the file: Round 1. Ben 4, Anna 1, Cleo 0", substring = true).assertExists()
        compose.onNodeWithText("Replace with longer copy").performScrollTo().performClick()

        compose.onNodeWithText("Replaced with the longer copy.").assertExists()
        compose.onNodeWithText("Longer copy in the file").assertDoesNotExist()
        says("Ben 4, Anna 1, Cleo 0").assertExists()
    }

    @Test
    fun `a game that cannot be exported is reported`() {
        val device = Device()
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        showArchive(device.start())
        picker.pick(folder.newFile("games.orrery"))
        export("Unreadable game")
        compose.onNodeWithText("Not exported", substring = true).assertIsDisplayed()
    }

    @Test
    fun `says nothing of saved games while the files are being read`() {
        val catalog = Device().start().catalog
        val unread = Archive(
            games = null,
            statistics = null,
            message = null,
            deleted = null,
            delete = {},
            restore = {},
            export = {},
            exportAll = {},
            import = {},
            longer = emptyList(),
            replace = {},
            keep = {},
        )
        compose.setContent { ArchiveScreen(unread, catalog, onOpen = {}, onBack = {}) }
        compose.onNodeWithText("Import games").assertExists()
        compose.onNodeWithText("No saved games.").assertDoesNotExist()
    }

    /** Every part of the screen at once: an offer, a message, games, statistics, the undo and then an open menu. */
    private fun audit() {
        val device = Device()
        val app = device.start()
        app.save(finished)
        app.save(running)
        app.save(running)
        runBlocking { app.delete(app.savedGames().first().id, Dispatchers.Unconfined) }
        val id = app.savedGames().first().id
        val document = folder.newFile("games.orrery")
        document.sink().buffer().use { app.export(listOf(id), it) }
        // The game here misses the last tap of the document.
        val shorter = document.readLines().dropLast(1).joinToString("") { "$it\n" }
        device.fileSystem.write("/files/games/${id.value}.jsonl".toPath()) { writeUtf8(shorter) }
        picker.pick(document)
        showArchive(app)
        compose.tap("Import games")
        compose.onNodeWithText("Longer copy in the file").assertExists()
        compose.onNodeWithText("Undo: deleted", substring = true).assertIsDisplayed()

        compose.assertScreenRules()
        menu("Finished")
        compose.assertScreenRules()
    }

    @Test
    fun `no brass, and nothing to tap on the bare ground`() = audit()

    @Test
    @Config(qualifiers = TABLET)
    fun `no brass and nothing on the bare ground on a tablet either`() = audit()

    @Test
    fun `the second tap of a slow double tap on Delete reaches nothing that moved under it`() {
        val app = Device().start()
        app.save(running)
        app.save(finished)
        showArchive(app)
        menu("Round 1")
        compose.onNodeWithText("Delete").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Delete").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Round 1").assertDoesNotExist()
        compose.onNodeWithText("Import games").performScrollTo()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Import games").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(0, picker.launched)

        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Import games").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, picker.launched)
    }
}
