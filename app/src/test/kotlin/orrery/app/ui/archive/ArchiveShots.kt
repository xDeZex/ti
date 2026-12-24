package orrery.app.ui.archive

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import okio.buffer
import okio.sink
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Picker
import orrery.app.Screen
import orrery.app.TABLET
import orrery.app.shoot

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveShots {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("archive-phone")

    // A test of its own: one that takes two pictures stops at the first that differs from its golden.
    @Test
    @Config(qualifiers = PHONE)
    fun statisticsPhone() {
        // The statistics are below the fold here.
        show()
        compose.onNodeWithText("Added by hand", substring = true).performScrollTo()
        compose.shoot("archive-statistics-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("archive-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun longerCopyPhone() = shootLongerCopy("archive-longer-copy-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun longerCopyTablet() = shootLongerCopy("archive-longer-copy-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun exportedPhone() = shootExported("archive-exported-phone")

    private fun shootExported(name: String) {
        val app = Device().start()
        repeat(3) { app.save(finished) }
        app.navigator.open(Screen.Archive)
        val picker = Picker()
        picker.pick(folder.newFile("games.orrery"))
        compose.show(app, picker)
        compose.onNodeWithText("Export all games").performScrollTo().performClick()
        compose.shoot(name)
    }

    private fun shootLongerCopy(name: String) {
        val device = Device()
        val app = device.start()
        app.save(finished)
        app.save(running)
        val id = app.savedGames().first().id
        val document = folder.newFile("games.orrery")
        document.sink().buffer().use { app.export(listOf(id), it) }
        // The game here misses the last tap of the document.
        val shorter = document.readLines().dropLast(1).joinToString("") { "$it\n" }
        device.fileSystem.write("/files/games/${id.value}.jsonl".toPath()) { writeUtf8(shorter) }
        app.navigator.open(Screen.Archive)
        val picker = Picker()
        picker.pick(document)
        compose.show(app, picker)
        compose.onNodeWithText("Import games").performClick()
        compose.shoot(name)
    }

    private fun shoot(name: String) {
        show()
        compose.shoot(name)
    }

    private fun show() {
        val device = Device()
        val app = device.start()
        app.save(running)
        app.saveWithFactions(finished)
        app.save(running)
        runBlocking { app.delete(app.savedGames().first().id, Dispatchers.Unconfined) }
        device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
        app.navigator.open(Screen.Archive)
        val picker = Picker()
        picker.pick(folder.newFile("notes.txt").apply { writeText("shopping\n") })
        compose.show(app, picker)
        // For the message line.
        compose.onNodeWithText("Import games").performClick()
    }
}
