package orrery.app.ui.design

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Backgrounding
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.clock.TimerRules
import orrery.game.clock.setTimer
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.store.Clock
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.FakeClock
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.vote

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND

/** Five minutes a turn, two for a choice, five for the table, ten in the bank. */
private val RULES = TimerRules.Default

/** The strip by itself, given a state and a clock as any device of the table has them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class TimerStripTest {
    @get:Rule
    val compose = createComposeRule()

    private val clock = FakeClock(0)
    private val sight = Backgrounding()
    private var looks = 0
    private val watched = Clock { clock.now().also { looks++ } }
    private var state by mutableStateOf<GameState?>(null)
    private lateinit var play: Script

    private fun show(script: Script, onOpen: (() -> Unit)? = null) {
        play = script
        now()
        compose.setContent {
            Seen {
                Window {
                    TimerStrip(
                        rememberTimer(watched, checkNotNull(state)),
                        large = true,
                        { act ->
                            play.now = clock.time
                            play.act(act)
                            state = play.state
                        },
                        onOpen,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Seen(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalLifecycleOwner provides sight) { StillTheme(content = content) }

    /** The state after the latest act, at the time of that act. */
    private fun now() {
        clock.time = play.now
        state = play.state
    }

    private fun timed(seats: Int = 4, startIn: Phase = Phase.Action, then: Script.() -> Unit = {}) =
        game(seats, startIn = startIn) {
            act { setTimer(RULES) }
            then()
            // The clocks begin at the time the strip is first shown.
            now -= SECOND
        }

    private fun pass(millis: Long) {
        clock.time += millis
        compose.mainClock.advanceTimeBy(1_100)
        compose.waitForIdle()
    }

    private fun sees(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertIsDisplayed() }

    @Test
    fun `without a timer there is no strip`() {
        show(game())
        compose.onNodeWithText("Pause").assertDoesNotExist()
    }

    @Test
    fun `it counts the allowance, then the bank, then the time over`() {
        show(timed())
        sees("5:00", "Anna", "Bank 10:00")
        pass(SECOND)
        sees("4:59")
        pass(5 * MINUTE)
        sees("9:59", "From the bank")
        pass(10 * MINUTE + 39 * SECOND)
        sees("+0:40", "Over time")
    }

    @Test
    fun `no second is shown before it is full, left or over`() {
        show(timed())
        pass(5 * MINUTE - 985)
        sees("0:01")
        pass(10 * MINUTE + 1_000)
        sees("+0:00")
        pass(40 * SECOND)
        sees("+0:40")
        pass(984)
        sees("+0:40")
        pass(1)
        sees("+0:41")
    }

    @Test
    fun `nobody looks at the time out of sight, and back in sight it is right at once`() {
        show(timed())
        compose.runOnIdle { sight.leave() }
        compose.waitForIdle()
        val before = looks
        pass(MINUTE)
        assertEquals(before, looks)
        compose.runOnIdle { sight.comeBack() }
        compose.waitForIdle()
        sees("4:00")
    }

    @Test
    fun `nor in a game that is only looked at`() {
        play = timed()
        now()
        compose.setContent {
            CompositionLocalProvider(LocalReadOnly provides true) {
                Seen { rememberTimer(watched, checkNotNull(state)) }
            }
        }
        pass(MINUTE)
        assertEquals(0, looks)
    }

    @Test
    fun `only the bank that runs is composed again`() {
        play = timed()
        now()
        val composed = mutableMapOf(ANNA to 0, BEN to 0)
        compose.setContent {
            Seen {
                val timer = checkNotNull(rememberTimer(clock, checkNotNull(state)))
                composed.keys.toList().forEach { seat -> Bank(timer, seat) { composed.merge(seat, 1, Int::plus) } }
            }
        }
        compose.waitForIdle()
        val first = composed.toMap()
        pass(6 * MINUTE)
        pass(SECOND)
        assertEquals(first.getValue(ANNA) + 2, composed[ANNA])
        assertEquals(first[BEN], composed[BEN])
    }

    @Composable
    private fun Bank(timer: RunningTimer, seat: SeatId, onComposed: () -> Unit) {
        Text(countdown(timer.bank(seat)))
        SideEffect(onComposed)
    }

    @Test
    fun `every kind of decision says whose clock it is`() {
        show(timed(startIn = Phase.Strategy))
        sees("2:00", "Anna")

        play = timed { everyonePasses() }
        now()
        sees("5:00", "Everyone")

        play = timed {
            agendaPhase()
            openAgenda()
        }
        now()
        sees("5:00", "Before the vote")
        play.vote(Choice.For, 1, BEN)
        play.now -= SECOND
        now()
        sees("2:00", "Cleo")
    }

    @Test
    fun `whoever follows a card has one clock together, which an answer does not touch`() {
        show(
            timed(startIn = Phase.Strategy) {
                pick(1, 2, 3, 4, 5, 6, 7, 8)
                startActionPhase()
                play(1)
            },
        )
        sees("2:00", "The others")
        pass(MINUTE)
        play.now = clock.time
        play.follow(BEN)
        state = play.state
        compose.waitForIdle()
        sees("1:00", "The others")
        pass(MINUTE + 5 * SECOND)
        sees("+0:05", "Over time")
    }

    @Test
    fun `pause holds the clock, and resume lets it go on`() {
        show(timed())
        pass(MINUTE)
        compose.onNodeWithText("Pause").assertInReach().performClick()
        pass(30 * MINUTE)
        sees("4:00")
        compose.onNodeWithContentDescription("paused", substring = true).assertIsDisplayed()
        // The stage bar says it.
        compose.onAllNodesWithText("Paused").assertCountEquals(0)
        compose.onNodeWithText("Resume").assertInReach().performClick()
        pass(SECOND)
        sees("3:59")
    }

    /** As when another device at the table ends the turn, a while ago by the time it is known here. */
    @Test
    fun `a state that changes from outside is shown at once`() {
        show(timed())
        pass(3 * MINUTE)
        sees("2:00")
        play.now = clock.time - 2 * SECOND
        play.endTurn()
        compose.mainClock.autoAdvance = false
        state = play.state
        // The old time or the new one, and nothing between them.
        val seen = List(5) {
            compose.mainClock.advanceTimeByFrame()
            listOf("2:00", "4:58").filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        }
        assertEquals(emptyList(), seen.filter { it.size != 1 })
        sees("4:58", "Ben")
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `a clock put right shows the right time, back or forward`() {
        show(timed())
        pass(10 * SECOND)
        sees("4:50")
        pass(-2 * SECOND)
        sees("4:52")
        pass(5 * SECOND)
        sees("4:47")
        // Before the turn even began.
        pass(-MINUTE)
        sees("5:00")
        pass(MINUTE + SECOND)
        sees("4:46")
    }

    @Test
    fun `nothing moves when a digit goes`() {
        show(timed())
        pass(5 * MINUTE)
        val before = listOf("Anna", "Pause").map { place(it) }
        sees("10:00")
        pass(SECOND)
        sees("9:59")
        assertEquals(before, listOf("Anna", "Pause").map { place(it) })
    }

    @Test
    fun `it is read out as a person would say it, and never by itself`() {
        show(timed())
        val says = { text: String -> compose.onNodeWithContentDescription(text).assertExists() }
        says("Anna: 5 minutes left, then 10 minutes in the bank")
        pass(SECOND)
        says("Anna: over 4 minutes left, then 10 minutes in the bank")
        pass(4 * MINUTE + 24 * SECOND)
        says("Anna: under 40 seconds left, then 10 minutes in the bank")
        pass(MINUTE)
        says("Anna: over 9 minutes left in the bank")
        pass(11 * MINUTE)
        says("Anna: 1 minute over time")
        assertNull(strip().config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun `it opens the timer where there is one to open, beside the pause`() {
        var opened = 0
        show(timed(), onOpen = { opened++ })
        compose.onNodeWithText("5:00").assertInReach().performClick()
        assertEquals(1, opened)
        compose.onNodeWithText("Pause").performClick()
        assertEquals(1, opened)
        compose.assertScreenRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `without one to open it takes no tap`() {
        show(timed())
        compose.onNodeWithText("5:00").assertHasNoClickAction()
    }

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun `with a large font on a phone all of it is there`() {
        show(timed())
        sees("5:00", "Anna", "Bank 10:00")
        compose.onNodeWithText("Pause").assertInReach()
    }

    /** The strip as one thing to TalkBack. */
    private fun strip() = compose.onNodeWithContentDescription(" ", substring = true).fetchSemanticsNode()

    private fun place(text: String) =
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
}
