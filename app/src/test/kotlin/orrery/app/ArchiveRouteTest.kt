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
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.game.GameId
import orrery.game.score.adjustPoints
import orrery.store.SettingsFile
import orrery.testkit.BEN
import orrery.testkit.game

/** The system's file picker, answering at once with [picked]; null is the user backing out. */
internal class Picker :
    ActivityResultRegistry(),
    ActivityResultRegistryOwner {
    var picked: Uri? = null
    var launched = 0
        private set
    override val activityResultRegistry get() = this

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        launched++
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

    private fun show(app: AppState, io: CoroutineDispatcher = Dispatchers.Unconfined) {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                ArchiveRoute(app, io) { archive = it }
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

    private val ids get() = archive.games.orEmpty().map { it.id }

    @Test
    fun `opening the archive reads each game once`() {
        appWithGames(3)
        val read = mutableListOf<String>()
        val counting = object : ForwardingFileSystem(device.fileSystem) {
            override fun source(file: Path): Source {
                if (file.name.endsWith(".jsonl")) read += file.name
                return super.source(file)
            }
        }
        val app = device.start(games = counting)
        read.clear()
        show(app)
        assertEquals(3, ids.size)
        assertEquals(3, archive.statistics?.statistics?.running)
        assertEquals(read.distinct(), read)
    }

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
    fun `a file with an older version of a game here says it was not taken`() {
        val app = appWithGames(1)
        show(app)
        val document = folder.newFile("games.orrery")
        pick(document)
        ask { export(ids) }
        app.openGame(ids.single())
        app.session.perform { adjustPoints(BEN, 1) }
        val played = app.session.state.value?.log

        ask { import() }
        assertEquals("1 game is further along here than in the file and was left as it is.", archive.message)
        app.openGame(ids.single())
        assertEquals(played, app.session.state.value?.log)
    }

    /** One game played on for a point and exported into a document, which is picked. */
    private fun exportedAfterAPoint(app: AppState): File {
        val document = folder.newFile("games.orrery")
        pick(document)
        app.openGame(ids.single())
        app.session.perform { adjustPoints(BEN, 1) }
        ask { export(ids) }
        return document
    }

    /** The game here goes back to what [document] held before its last tap, and is opened so. */
    private fun AppState.fallBehind(document: File, id: GameId) {
        val shorter = document.readLines().dropLast(1).joinToString("") { "$it\n" }
        device.fileSystem.write("/files/games/${id.value}.jsonl".toPath()) { writeUtf8(shorter) }
        openGame(id)
    }

    @Test
    fun `a longer copy of the open game is offered, and taking it moves the open game on`() {
        val app = appWithGames(1)
        show(app)
        val id = ids.single()
        val document = exportedAfterAPoint(app)
        val longer = app.session.state.value?.log
        app.fallBehind(document, id)

        ask { import() }
        assertEquals("The file has a longer copy of 1 game.", archive.message)
        assertEquals(listOf(id), archive.longer.map { it.inFile.id })

        ask { replace(id) }
        assertEquals("Replaced with the longer copy.", archive.message)
        assertEquals(longer, app.session.state.value?.log)
        assertEquals(emptyList(), archive.longer)
    }

    @Test
    fun `a longer copy that is not wanted changes nothing`() {
        val app = appWithGames(1)
        show(app)
        val id = ids.single()
        app.fallBehind(exportedAfterAPoint(app), id)
        val here = app.session.state.value?.log

        ask { import() }
        ask { keep(id) }
        assertEquals(emptyList(), archive.longer)
        app.openGame(id)
        assertEquals(here, app.session.state.value?.log)
    }

    @Test
    fun `a game that was played on since the offer is not replaced`() {
        val app = appWithGames(1)
        show(app)
        val id = ids.single()
        app.fallBehind(exportedAfterAPoint(app), id)
        ask { import() }
        app.session.perform { adjustPoints(BEN, 2) }
        val here = app.session.state.value?.log

        ask { replace(id) }
        assertEquals("Not replaced: the game here has changed since the import.", archive.message)
        assertEquals(here, app.session.state.value?.log)
        app.openGame(id)
        assertEquals(here, app.session.state.value?.log)
    }

    @Test
    fun `a shorter copy is told apart from one that went another way`() {
        val app = appWithGames(1)
        show(app)
        val id = ids.single()
        val document = exportedAfterAPoint(app)

        app.session.perform { adjustPoints(BEN, 1) }
        ask { import() }
        assertEquals("1 game is further along here than in the file and was left as it is.", archive.message)

        app.fallBehind(document, id)
        app.session.perform { adjustPoints(BEN, 2) }
        ask { import() }
        assertEquals("1 game went another way here than in the file; the one here was kept.", archive.message)
        assertEquals(emptyList(), archive.longer)
    }

    @Test
    fun `a damaged game whose copy is whole says how to take the copy`() {
        val app = appWithGames(1)
        show(app)
        val document = folder.newFile("games.orrery")
        pick(document)
        ask { export(ids) }
        val path = "/files/games/${ids.single().value}.jsonl".toPath()
        val header = device.fileSystem.read(path) { readUtf8Line() }
        device.fileSystem.write(path) { writeUtf8("$header\njunk\n") }

        ask { import() }
        assertEquals(true, archive.message?.contains("Delete"))
    }

    @Test
    fun `an import says when a game it added cannot be read`() {
        show(appWithGames(0))
        val document = folder.newFile("games.orrery")
        document.writeText("{\"schema\":2,\"gameId\":\"newer\"}\n")
        pick(document)

        ask { import() }
        assertEquals(true, archive.message?.startsWith("1 game imported. "))
        assertEquals(true, archive.message?.contains("cannot be read to the end"))
    }

    @Test
    fun `an import that fails partway says what was added before`() {
        val app = appWithGames(2)
        show(app)
        val chosen = ids
        val document = folder.newFile("games.orrery")
        pick(document)
        ask { export(chosen) }
        chosen.forEach { id -> ask { delete(id) } }
        // Where the second game would be written first stands a folder that cannot be cleared.
        device.fileSystem.createDirectories("/files/games/${chosen[1].value}.tmp/full".toPath())

        ask { import() }
        assertEquals(listOf(chosen[0]), ids)
        assertEquals(true, archive.message?.startsWith("1 of 2 games imported, then it failed:"))
    }

    /** Takes the work and never does it, as files that are still being read. */
    private object Never : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
    }

    @Test
    fun `the games are unknown until the files have been read`() {
        show(appWithGames(1), Never)
        assertNull(archive.games)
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
