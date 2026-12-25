package orrery.app.ui.agenda

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.SMALL_PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertWordsWhole
import orrery.app.tapButton
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
class RiderNamesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun kindsAreWhole() {
        val play = game(seats = 6) {
            agendaPhase()
            openAgenda("Test motion")
        }
        compose.setContent { Shell(Device().start(play, Screen.Now)) }
        compose.tapButton("Rider or prediction")
        listOf("Imperial Rider", "Politics Rider", "Other rider", "Prediction only")
            .forEach { compose.assertWordsWhole(it) }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `the kinds of rider are whole words on a phone`() = kindsAreWhole()

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = 2f)
    fun `the kinds of rider are whole words on a small phone with large text`() = kindsAreWhole()

    @Test
    @Config(qualifiers = TABLET, fontScale = 2f)
    fun `the kinds of rider are whole words on a tablet with large text`() = kindsAreWhole()
}
