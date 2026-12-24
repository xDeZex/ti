package orrery.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.combat.Course
import orrery.combat.Side
import orrery.testkit.ANNA
import orrery.testkit.BEN

/** The battle of a shared game on the device of one who fights it, Anna or Ben. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedFightShots {
    @get:Rule
    val compose = createComposeRule()

    private val begun = AnnaOnBen.rolledUntil { true }
    private val hit = AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) }.seenAfter(null)

    private fun show(
        name: String,
        course: Course,
        screen: Screen.InGame,
        claims: Claims = Claims(mine = setOf(BEN)),
        change: AppState.() -> Unit = {},
    ) {
        val app = Device().startShared(course, screen).apply(change)
        val sharing = FakeSharing(SharingState.Following(connected = true), claims)
        compose.setContent { Shell(app, sharing = sharing) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun wayPhone() = way("shared-fight-way-phone")

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun waySideways() = way("shared-fight-way-phone-sideways")

    @Test
    @Config(qualifiers = TABLET)
    fun wayTablet() = way("shared-fight-way-tablet")

    private fun way(name: String) = show(name, hit, Screen.Now)

    @Test
    @Config(qualifiers = PHONE)
    fun otherWayPhone() = show("shared-fight-others-way-phone", begun, Screen.Now, Claims(mine = setOf(ANNA)))

    @Test
    @Config(qualifiers = PHONE)
    fun rollOfAnotherPhone() = show("shared-fight-others-roll-phone", begun, Screen.Fight)

    @Test
    @Config(qualifiers = PHONE)
    fun hitsOfAnotherPhone() = show("shared-fight-others-hits-phone", hit, Screen.Fight, Claims(mine = setOf(ANNA)))

    @Test
    @Config(qualifiers = PHONE)
    fun cutOffPhone() = show("shared-fight-cut-off-phone", hit, Screen.Fight) { cutOff() }

    @Test
    @Config(qualifiers = PHONE)
    fun unreadablePhone() = show("shared-fight-unreadable-phone", begun, Screen.Combat) { newerBattle() }
}
