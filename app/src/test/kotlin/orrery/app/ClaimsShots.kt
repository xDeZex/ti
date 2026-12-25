package orrery.app

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.game.round.Phase
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.DAN
import orrery.testkit.EVE
import orrery.testkit.Script
import orrery.testkit.game

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClaimsShots {
    @get:Rule
    val compose = createComposeRule()

    private val here = Claims(mine = setOf(BEN, DAN), elsewhere = setOf(ANNA, EVE))
    private val joined = SharingState.Following(connected = true)

    private fun show(play: Script, claims: Claims, state: SharingState = joined, screen: Screen.InGame = Screen.Now) {
        val app = Device().start(play, screen)
        compose.setContent { Shell(app, sharing = FakeSharing(state, claims)) }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun askedPhone() = asked("claims-asked-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun askedTablet() = asked("claims-asked-tablet")

    private fun asked(name: String) {
        show(game(seats = 6), Claims(elsewhere = setOf(ANNA), asked = false))
        compose.onNodeWithContentDescription("Ben").performClick()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun devicesPhone() = devices("claims-devices-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun devicesTablet() = devices("claims-devices-tablet")

    private fun devices(name: String) {
        show(game(seats = 6), here, screen = Screen.Devices)
        compose.onNodeWithContentDescription("Ben").performScrollTo()
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun othersTurnPhone() = turn("claims-others-turn-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun othersTurnTablet() = turn("claims-others-turn-tablet")

    private fun turn(name: String) {
        show(game(seats = 6), here)
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun flatTablet() {
        val app = Device().start(game(seats = 6), Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app, sharing = FakeSharing(joined, here)) }
        compose.shoot("claims-flat-tablet")
    }

    /** The least width that "Pass for" and "End turn" get: three to an edge, and a long name. */
    @Test
    @Config(qualifiers = PHONE)
    fun flatPhone() {
        val play = longNamed(8) {
            pick(1, 2, 3, 4, 5, 6, 7, 8)
            startActionPhase()
            repeat(2) { endTurn() }
        }
        val app = Device().start(play, Screen.Table)
        app.chooseTable(TableLook(flat = true))
        compose.setContent { Shell(app, sharing = FakeSharing(joined, Claims(mine = setOf(BEN)))) }
        compose.shoot("claims-flat-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun secondaryPhone() = secondary("claims-secondary-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun secondaryTablet() = secondary("claims-secondary-tablet")

    private fun secondary(name: String) {
        val play = game(seats = 6, startIn = Phase.Strategy) {
            pick(1, 2, 3, 4, 5, 6)
            startActionPhase()
            play(1)
        }
        show(play, here)
        compose.shoot(name)
    }
}
