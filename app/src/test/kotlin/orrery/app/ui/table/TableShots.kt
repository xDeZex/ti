package orrery.app.ui.table

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.clock.pauseClock
import orrery.game.log.setEliminated
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.store.TableLook
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

/** Each shot at a turn in the middle of a round: cards used and not, points, and one seat that has passed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TableShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun standPhone3() = shoot("table-stand-3-phone", seats = 3)

    @Test
    @Config(qualifiers = PHONE)
    fun standPhone8() = shoot("table-stand-8-phone", seats = 8)

    /** The first two have used a card, and one of them has the other left. */
    private fun used() = midRound(3).apply {
        play(3)
        everyonesDone()
        endTurn()
        play(1)
        everyonesDone()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun standUsed() = shoot("table-stand-used-phone", play = used())

    @Test
    @Config(qualifiers = TABLET)
    fun flatUsed() = shoot("table-flat-used-tablet", look = Flat, play = used())

    @Test
    @Config(qualifiers = TABLET)
    fun standTablet3() = shoot("table-stand-3-tablet", seats = 3)

    @Test
    @Config(qualifiers = TABLET)
    fun standTablet6() = shoot("table-stand-6-tablet", seats = 6)

    @Test
    @Config(qualifiers = TABLET)
    fun standTablet8() = shoot("table-stand-8-tablet", seats = 8)

    @Test
    @Config(qualifiers = TABLET)
    fun standDay6() = shoot("table-stand-6-day-tablet", seats = 6, Theme.Day)

    @Test
    @Config(qualifiers = TABLET)
    fun paused() = shoot("table-paused-tablet", seats = 6, paused = true)

    @Test
    @Config(qualifiers = PHONE)
    fun pausedPhone() = shoot("table-paused-phone", seats = 6, paused = true)

    /** Outside the turns the phase's own panel fills the screen, turned to whoever the table waits for. */
    @Test
    @Config(qualifiers = TABLET)
    fun flatStrategy() = shoot(
        "table-flat-strategy-tablet",
        look = Flat,
        play = game(seats = 6, startIn = Phase.Strategy) { pick(1, 2) },
    )

    /** The stage bar says the phase while the others answer a card. */
    @Test
    @Config(qualifiers = PHONE)
    fun standSecondaries() = shoot("table-stand-secondaries-phone", play = midRound(6).apply { play(3) })

    @Test
    @Config(qualifiers = PHONE)
    fun flatStatus() = shoot("table-flat-status-phone", look = Flat, play = atReveal())

    /** A sheet faces the same player as the panel it belongs to. */
    @Test
    @Config(qualifiers = TABLET)
    fun flatReveal() {
        val app = Device().start(atReveal(), Screen.Table)
        app.chooseTable(Flat.copy(shift = 2))
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Reveal objective").performClick()
        compose.shoot("table-flat-reveal-tablet", compose.onNode(isDialog()))
    }

    private fun atReveal() = game(seats = 6) {
        everyonePasses()
        act { finishStep(StatusStep.ScoreObjectives) }
    }

    /** The worst case for the room: a game that can only be looked at. */
    @Test
    @Config(qualifiers = PHONE)
    fun problem() = shoot("table-problem-phone", seats = 6, damaged = true)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet3() = shoot("table-flat-3-tablet", seats = 3, look = Flat)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet6() = shoot("table-flat-6-tablet", seats = 6, look = Flat)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet8() = shoot("table-flat-8-tablet", seats = 8, look = Flat)

    @Test
    @Config(qualifiers = TABLET)
    fun flatDay8() = shoot("table-flat-8-day-tablet", seats = 8, Theme.Day, look = Flat)

    @Test
    @Config(qualifiers = TABLET)
    fun flatTurned() = shoot("table-flat-6-turned-tablet", seats = 6, look = Flat.copy(turn = 1))

    @Test
    @Config(qualifiers = PHONE)
    fun flatPhone8() = shoot("table-flat-8-phone", seats = 8, look = Flat)

    @Test
    @Config(qualifiers = PHONE)
    fun flatPhone3() = shoot("table-flat-3-phone", seats = 3, look = Flat.copy(turn = 1))

    @Test
    @Config(qualifiers = PHONE)
    fun flatTurnedPhone6() = shoot("table-flat-6-turned-phone", seats = 6, look = Flat.copy(turn = 1))

    @Test
    @Config(qualifiers = PHONE)
    fun flatTurnedPhone8() = shoot("table-flat-8-turned-phone", seats = 8, look = Flat.copy(turn = 3))

    /** No room to lie flat, so it stands. */
    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun flatSidewaysPhone() = shoot("table-flat-6-sideways-phone", seats = 6, look = Flat)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun pausedSidewaysPhone() = shoot("table-paused-sideways-phone", seats = 6, paused = true)

    /** The last of the largest table has the turn, so the list of seats has scrolled to their row. */
    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun standSidewaysPhoneLastSeat() = shoot(
        "table-stand-8-last-sideways-phone",
        play = game(seats = 8, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            repeat(7) { endTurn() }
        },
    )

    /** An eliminated seat is shown as out. */
    @Test
    @Config(qualifiers = TABLET)
    fun standEliminated() = shoot("table-stand-eliminated-tablet", play = withoutOne())

    @Test
    @Config(qualifiers = PHONE)
    fun flatEliminated() = shoot("table-flat-eliminated-phone", look = Flat, play = withoutOne())

    private fun withoutOne() = midRound(6).apply { act { setEliminated(ANNA, true) } }

    private fun shoot(
        name: String,
        seats: Int = 6,
        theme: Theme = Theme.Night,
        damaged: Boolean = false,
        look: TableLook = TableLook(),
        paused: Boolean = false,
        play: Script = midRound(seats),
    ) {
        val device = Device()
        var app = device.start(play, Screen.Table)
        app.chooseTheme(theme)
        app.chooseTable(look.copy(turn = 0))
        if (paused) app.session.perform { pauseClock() }
        if (damaged) {
            device.damageOpenGame()
            app = device.start()
        }
        compose.setContent { Shell(app) }
        compose.waitForIdle()
        // By hand, so after the middle has turned to the active player.
        if (look.turn != 0) app.chooseTable(look)
        device.clock.time += 47 * 60_000
        compose.mainClock.advanceTimeBy(10_000)
        compose.shoot(name)
    }
}

private val Flat = TableLook(flat = true)

/** The second seat has passed and the third is on the move. */
internal fun midRound(seats: Int) = game(seats, startIn = Phase.Strategy) {
    pick(*(1..if (seats <= 4) seats * 2 else seats).toList().toIntArray())
    startActionPhase()
    points(BEN, 4)
    points(CLEO, 7)
    endTurn()
    pass()
}
