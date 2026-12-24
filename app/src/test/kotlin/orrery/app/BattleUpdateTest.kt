package orrery.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.ui.combat.Course
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.combat.fight
import orrery.testkit.CATALOG
import orrery.testkit.game

private const val GONE_NOTE = "The battle saved here is gone"
private const val WARNING = "A battle is under way. An update may not keep it."

/** What an update costs a battle, and where that is said. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class BattleUpdateTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    private val file = "/files/battle.json".toPath()

    /** As an app with other battles left it. */
    private fun older(game: String? = null) {
        device.fileSystem.createDirectories("/files".toPath())
        val of = game?.let { ""","game":"$it"""" }.orEmpty()
        device.fileSystem.write(file) { writeUtf8("""{"version":4$of,"matchup":{}}""") }
    }

    @Test
    fun `a battle that this version cannot read is said to be gone, once`() {
        older()
        val app = device.start()
        app.navigator.open(Screen.Battle)
        compose.setContent { Shell(app) }
        compose.onNodeWithText(GONE_NOTE).assertIsDisplayed()

        compose.runOnIdle { assertNull(device.start().combat.battle(null)) }
        assertEquals(false, device.fileSystem.exists(file), "nothing is left to say it of after a restart")
    }

    @Test
    fun `it stays to be read until Combat is opened`() {
        older()
        device.start()
        assertEquals(true, device.fileSystem.exists(file))
    }

    @Test
    fun `nothing is said where there was no battle`() {
        val app = device.start()
        app.navigator.open(Screen.Battle)
        compose.setContent { Shell(app) }
        compose.onAllNodesWithText(GONE_NOTE).assertCountEquals(0)
    }

    @Test
    fun `deleting the game leaves nothing to say`() {
        val app = device.start(game(seats = 3) {})
        val id = checkNotNull(app.session.state.value).id
        older(id.value)
        val next = device.start()
        next.navigator.home()
        runBlocking { next.delete(id, Dispatchers.Unconfined) }
        assertEquals(false, device.fileSystem.exists(file))
    }

    private fun about(begin: Boolean) {
        val app = device.start()
        if (begin) app.combat.play(null, Course(checkNotNull(AnnaOnBen.fight(CATALOG, 1))))
        app.navigator.open(Screen.About)
        compose.setContent { Shell(app, UpdateState.Available(release(57))) }
    }

    @Test
    fun `About warns of an update while a battle is under way`() {
        about(begin = true)
        compose.onNodeWithText(WARNING).assertIsDisplayed()
    }

    @Test
    fun `About says nothing of battles when there is none`() {
        about(begin = false)
        compose.onAllNodesWithText(WARNING).assertCountEquals(0)
    }
}
