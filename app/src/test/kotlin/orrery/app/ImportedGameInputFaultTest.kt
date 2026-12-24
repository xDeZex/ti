package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import kotlin.test.assertTrue
import okio.Buffer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ImportedGameInputFaultTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()

    /** An export of one game of three seats, as anyone can write it. */
    private fun export(name: String = "Anna") = Buffer().writeUtf8(
        """{"schema":1,"gameId":"bad"}""" + "\n" +
            """{"t":"act","at":1800000000000,"events":[{"t":"gameCreated","seats":[""" +
            """{"id":0,"name":"$name","color":"red"},{"id":1,"name":"Ben","color":"blue"},""" +
            """{"id":2,"name":"Cleo","color":"green"}],"ruleset":{"pok":true,"thundersEdge":true,""" +
            """"vpTarget":10,"galacticEvents":[]},"speaker":0}]}""" + "\n",
    )

    @Test
    fun `an imported player name of any length leaves Home usable`() {
        device.start().import(export(name = "A".repeat(300_000)))
        // The next start, also the one that follows the crash: it opens no game but still lists this one.
        val app = device.start(crashedAt = 5)
        compose.setContent { Shell(app) }
        compose.waitForIdle()
        val drawn = compose.onAllNodesWithText("AAAA", substring = true).fetchSemanticsNodes()
        val tallest = drawn.maxOf { it.size.height }
        // A phone of this size is 2400 pixels high; "New game" and the archive come after the game's card.
        assertTrue(tallest < 2400, "one player's name is $tallest pixels high on Home")
    }
}
