package orrery.app.ui.now

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.AppState
import orrery.app.Device
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.assertInReach
import orrery.game.clock.TimerRules
import orrery.game.round.Phase
import orrery.game.setup.renameSeat
import orrery.store.TableLook
import orrery.testkit.game

/** A ten-inch tablet on its side, 2560x1600 at 320 dpi, less the system's bars. */
private const val TABLET_INSET = "w1280dp-h744dp-land-xhdpi"

/** All eight strategy cards are what one picks from, so all are in sight, with a timer and long names. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
@Config(qualifiers = TABLET_INSET)
class StrategyFitTest {
    @get:Rule
    val compose = createComposeRule()

    private var app by mutableStateOf<AppState?>(null)

    private val names = listOf(
        "Christina-Maria",
        "Bartholomew",
        "Jo",
        "Konstantin",
        "Ali",
        "Sebastian",
        "Wen",
        "Miriam",
    )

    @Test
    fun `on Now`() = allInSight(Screen.Now)

    @Test
    fun `standing on the table`() = allInSight(Screen.Table, TableLook())

    @Test
    fun `lying flat, the panel at a long edge`() = allInSight(Screen.Table, TableLook(flat = true))

    @Test
    fun `lying flat, the panel at a short edge`() = allInSight(Screen.Table, TableLook(flat = true, shift = 2))

    /** At every pick, as each player's name heads the screen in turn and taken cards carry their holders. */
    private fun allInSight(screen: Screen.InGame, look: TableLook? = null) {
        compose.setContent { app?.let { Shell(it) } }
        for (taken in 0..7) {
            val play = game(seats = 8, startIn = Phase.Strategy) {
                state.setup.seats.forEachIndexed { index, seat -> act { renameSeat(seat.id, names[index]) } }
                pick(*IntArray(taken) { it + 1 })
            }
            app = Device().start(play, screen, TimerRules.Default).also { started ->
                look?.let(started::chooseTable)
            }
            compose.waitForIdle()
            play.state.setup.ruleset.strategyCards().forEach {
                compose.onNodeWithContentDescription("${it.initiative} ${it.name}", substring = true).assertInReach()
            }
        }
    }
}
