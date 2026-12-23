package orrery.app.ui.now

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.game.log.setEliminated
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class FinalListTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the winner comes first and an eliminated seat last, however many points it has`() {
        val app = Device().start(
            game(seats = 3) {
                points(ANNA, 5)
                points(BEN, 1)
                points(CLEO, 2)
                act { setEliminated(ANNA, true) }
                endGame(BEN)
            },
        )
        compose.setContent { Shell(app) }

        val top = { name: String ->
            compose.onNode(hasText(name) and hasClickAction()).getUnclippedBoundsInRoot().top
        }
        assertEquals(listOf("Ben", "Cleo", "Anna"), listOf("Anna", "Ben", "Cleo").sortedBy { top(it) })
    }
}
