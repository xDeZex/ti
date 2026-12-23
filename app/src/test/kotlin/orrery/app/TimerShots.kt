package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.now.crowded
import orrery.app.ui.table.midRound
import orrery.game.clock.TimerRules
import orrery.game.clock.pauseClock
import orrery.game.round.Phase
import orrery.game.score.unrevealed
import orrery.store.TableLook
import orrery.store.Theme
import orrery.testkit.Script
import orrery.testkit.game

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND

/** What the turn timer looks like while it runs: under the bar on top, and in the middle of the table. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("timer-now-phone")

    @Test
    @Config(qualifiers = PHONE)
    fun dayPhone() = shoot("timer-now-day-phone", theme = Theme.Day)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun largeTextPhone() = shoot("timer-now-large-text-phone", crowded())

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("timer-now-tablet")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun sidewaysPhone() = shoot("timer-now-sideways-phone", crowded())

    @Test
    @Config(qualifiers = PHONE)
    fun bankPhone() = shoot("timer-bank-phone", passed = 7 * MINUTE)

    @Test
    @Config(qualifiers = TABLET)
    fun overTablet() = shoot("timer-over-tablet", passed = 15 * MINUTE + 40 * SECOND)

    @Test
    @Config(qualifiers = PHONE)
    fun pausedPhone() = shoot("timer-paused-phone", passed = MINUTE, paused = true)

    @Test
    @Config(qualifiers = PHONE)
    fun answersPhone() = shoot("timer-answers-phone", crowded { play(5) })

    @Test
    @Config(qualifiers = TABLET)
    fun answersTablet() = shoot("timer-answers-tablet", answered())

    @Test
    @Config(qualifiers = TABLET)
    fun statusTablet() = shoot("timer-status-tablet", inStatus())

    @Test
    @Config(qualifiers = PHONE)
    fun scorePhone() = shoot("timer-score-phone", screen = Screen.Score)

    @Test
    @Config(qualifiers = TABLET)
    fun combatTablet() = shoot("timer-combat-tablet", screen = Screen.Combat)

    @Test
    @Config(qualifiers = TABLET)
    fun standTablet() = shoot("timer-stand-tablet", screen = Screen.Table)

    @Test
    @Config(qualifiers = TABLET)
    fun standOverTablet() =
        shoot("timer-stand-over-day-tablet", crowded(), Screen.Table, passed = 16 * MINUTE, theme = Theme.Day)

    @Test
    @Config(qualifiers = PHONE)
    fun standPhone() = shoot("timer-stand-8-phone", midRound(8), Screen.Table)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun standSidewaysPhone() = shoot("timer-stand-sideways-phone", midRound(8), Screen.Table)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet() = shoot("timer-flat-tablet", screen = Screen.Table, flat = true)

    @Test
    @Config(qualifiers = TABLET)
    fun flatCrowdedTablet() = shoot("timer-flat-8-tablet", crowded(), Screen.Table, passed = 7 * MINUTE, flat = true)

    @Test
    @Config(qualifiers = PHONE)
    fun flatPhone() = shoot("timer-flat-8-phone", midRound(8), Screen.Table, flat = true)

    /** The first seat sits at the narrow edge, so the middle is tall. */
    @Test
    @Config(qualifiers = PHONE)
    fun flatTallPhone() = shoot("timer-flat-tall-phone", game(seats = 6), Screen.Table, flat = true)

    @Test
    @Config(qualifiers = TABLET)
    fun answersTableTablet() = shoot("timer-table-answers-tablet", answered(), Screen.Table)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun picksTableSideways() = shoot(
        "timer-table-picks-sideways-phone",
        game(seats = 6, startIn = Phase.Strategy) { pick(1, 2) },
        Screen.Table,
    )

    private fun inStatus() = game {
        state.unrevealed().take(2).forEach { reveal(it.id) }
        everyonePasses()
    }

    private fun answered() = midRound(8).apply {
        endTurn()
        play(4)
    }

    private fun shoot(
        name: String,
        play: Script = midRound(6),
        screen: Screen.InGame = Screen.Now,
        passed: Long = 48 * SECOND,
        theme: Theme = Theme.Night,
        paused: Boolean = false,
        flat: Boolean = false,
    ) {
        val device = Device()
        val app = device.start(play, screen, TimerRules.Default)
        app.chooseTheme(theme)
        app.chooseTable(TableLook(flat = flat))
        compose.setContent { Shell(app) }
        compose.waitForIdle()
        device.clock.time += passed
        if (paused) app.session.perform { pauseClock() }
        compose.mainClock.advanceTimeBy(6_000)
        compose.shoot(name)
    }
}
