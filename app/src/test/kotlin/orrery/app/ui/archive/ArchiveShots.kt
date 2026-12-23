package orrery.app.ui.archive

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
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
    fun phone() {
        shoot("archive-phone")
        // The statistics are below the fold here.
        compose.onNodeWithText("Added by hand", substring = true).performScrollTo()
        compose.shoot("archive-statistics-phone")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("archive-tablet")

    private fun shoot(name: String) {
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
        compose.shoot(name)
    }
}
