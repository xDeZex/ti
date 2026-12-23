package orrery.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.score.adjustPoints
import orrery.store.SettingsFile
import orrery.testkit.BEN
import orrery.testkit.game

/** The system's file picker, answering at once with [picked]; null is the user backing out. */
internal class Picker :
    ActivityResultRegistry(),
    ActivityResultRegistryOwner {
    var picked: Uri? = null
    override val activityResultRegistry get() = this

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        val result = if (picked == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        dispatchResult(requestCode, result, Intent().setData(picked))
    }
}

/** What the archive screen is handed, and what it does when the screen asks. */
@RunWith(RobolectricTestRunner::class)
class ArchiveRouteTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val device = Device()
    private val picker = Picker()
    private lateinit var archive: Archive

    private fun show(app: AppState) {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                ArchiveRoute(app, Dispatchers.Unconfined) { archive = it }
            }
        }
        compose.waitForIdle()
    }

    private fun ask(what: Archive.() -> Unit) {
        compose.runOnIdle { archive.what() }
        compose.waitForIdle()
    }

    private fun pick(file: File) {
        picker.picked = Uri.fromFile(file)
    }

    private fun appWithGames(count: Int) = device.start().also { app ->
        repeat(count) {
            app.startGame(game(seats = 3).log.liveActs.first().events)
            app.navigator.home()
        }
    }

    private val ids get() = archive.games.map { it.id }

    @Test
    fun `the chosen games are written to the picked document and read back from it`() {
        val app = appWithGames(2)
        show(app)
        val chosen = ids
        val document = folder.newFile("games.orrery")
        pick(document)
        ask { export(chosen) }
        assertEquals(2, document.readLines().count { "\"schema\"" in it })
        assertNull(archive.message)

        chosen.forEach { id -> ask { delete(id) } }
        assertEquals(emptyList(), ids)

        ask { import() }
        assertEquals(chosen, ids)
        // What an import brought back is no longer offered as an undo.
        assertNull(archive.deleted)
        assertEquals("2 games imported.", archive.message)

        ask { import() }
        assertEquals("Nothing new: these games are already here.", archive.message)
    }

    @Test
    fun `a file with another version of a game here says it was not taken`() {
        val app = appWithGames(1)
        show(app)
        val document = folder.newFile("games.orrery")
        pick(document)
        ask { export(ids) }
        app.openGame(ids.single())
        app.session.perform { adjustPoints(BEN, 1) }
        val played = app.session.state.value?.log

        ask { import() }
        assertEquals("1 game here differs from the file's version, which was not taken.", archive.message)
        app.openGame(ids.single())
        assertEquals(played, app.session.state.value?.log)
    }

    @Test
    fun `backing out of the picker does nothing`() {
        show(appWithGames(1))
        ask { import() }
        ask { export(ids) }
        assertNull(archive.message)
        assertEquals(1, ids.size)
    }

    @Test
    fun `a file of another format imports nothing and says so`() {
        show(appWithGames(1))
        pick(folder.newFile("notes.txt").apply { writeText("shopping\n") })
        ask { import() }
        assertEquals("Not imported: This is not a file of Orrery games.", archive.message)
        assertEquals(1, ids.size)
    }

    @Test
    fun `a document that cannot be used is a message, not a crash`() {
        show(appWithGames(1))
        pick(File(folder.root, "no such folder/games.orrery"))
        ask { import() }
        assertNotNull(archive.message)
        ask { export(ids) }
        assertNotNull(archive.message)
    }

    @Test
    fun `deleting the open game closes it, also for the next start, and can be undone`() {
        val app = appWithGames(1)
        show(app)
        val id = ids.single()
        ask { delete(id) }
        assertNull(app.session.state.value)
        assertEquals(emptyList(), ids)
        assertNull(device.start().session.state.value)
        assertNull(SettingsFile(device.fileSystem, "/files/settings.json".toPath()).read().lastGame)

        assertEquals(id, archive.deleted?.id)
        ask { restore(id) }
        assertEquals(listOf(id), ids)
        assertNull(archive.deleted)
    }
}
