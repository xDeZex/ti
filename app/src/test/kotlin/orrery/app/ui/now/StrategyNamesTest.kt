package orrery.app.ui.now

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertWordsWhole
import orrery.game.round.Phase
import orrery.game.setup.renameSeat
import orrery.testkit.ANNA
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
@Config(qualifiers = "w360dp-h780dp-port-420dpi", fontScale = 2f)
class StrategyNamesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `with large text the strategy cards and their holders are whole words`() {
        val play = game(seats = 6, startIn = Phase.Strategy) {
            act { renameSeat(ANNA, "Christopher-James") }
            pick(1, 2)
        }
        compose.setContent { Shell(Device().start(play, Screen.Now)) }

        listOf("Christopher-James", "Leadership", "Diplomacy", "Construction", "Technology")
            .forEach { compose.assertWordsWhole(it) }
    }
}
