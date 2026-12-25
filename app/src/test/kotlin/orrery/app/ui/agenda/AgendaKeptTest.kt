package orrery.app.ui.agenda

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.AppState
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.sees
import orrery.app.tap
import orrery.app.tapButton
import orrery.catalog.AgendaOutcome
import orrery.game.agenda.Choice
import orrery.game.agenda.changeVote
import orrery.game.agenda.onTable
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.vote

/** What is open or typed on an agenda when the activity is destroyed, with the process or without it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AgendaKeptTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: AppState
    private var registry by mutableStateOf<SaveableStateRegistry?>(SaveableStateRegistry(null) { true })

    private fun show(play: Script.() -> Unit) {
        app = Device().start(
            game(seats = 3) {
                agendaPhase()
                play()
            },
        )
        compose.setContent {
            registry?.let { CompositionLocalProvider(LocalSaveableStateRegistry provides it) { Shell(app) } }
        }
    }

    /** The screens are gone and come back from what they saved, after what others did [meanwhile]. */
    private fun destroy(meanwhile: () -> Unit = {}) {
        val saved = compose.runOnIdle { checkNotNull(registry).performSave() }
        compose.runOnIdle { registry = null }
        compose.waitForIdle()
        compose.runOnIdle(meanwhile)
        compose.runOnIdle { registry = SaveableStateRegistry(saved) { true } }
        compose.waitForIdle()
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun inSheet(text: String) = button(text).performScrollTo()

    private fun noSheet() = compose.onNode(isDialog()).assertDoesNotExist()

    private fun field() = compose.onNode(hasSetTextAction())

    private fun changing() {
        show {
            openAgenda("Test motion")
            vote(Choice.For, 3)
        }
        compose.onNodeWithContentDescription("More: Ben").performScrollTo().performClick()
        compose.tap("Change vote")
        inSheet("Against").performClick()
        inSheet("Clear").performClick()
        inSheet("5").performClick()
    }

    private fun speakerDecides() = show {
        openCard("holy_planet_of_ixth")
        repeat(3) { abstain() }
    }

    @Test
    fun `a vote being changed is still open in its sheet, and closes once cast`() {
        changing()
        destroy()
        compose.onNodeWithText("Ben changes the vote").assertIsDisplayed()
        inSheet("Against").assertIsSelected()
        button("Cast").performClick()
        noSheet()
        compose.sees("Against 5")
        destroy()
        noSheet()
    }

    @Test
    fun `its sheet does not open again over other votes`() {
        changing()
        destroy { app.session.perform { changeVote(Choice.For, 4, BEN, onTable()) } }
        compose.sees("For 4")
        noSheet()
    }

    @Test
    fun `the name typed where the speaker decides is still there`() {
        speakerDecides()
        field().performScrollTo().performTextInput("Lodor")
        destroy()
        field().assertTextContains("Lodor")
        compose.sees("Record Lodor")
    }

    @Test
    fun `the question who controls the planet still stands`() {
        speakerDecides()
        field().performScrollTo().performTextInput("Lodor")
        compose.tapButton("Record Lodor")
        destroy()
        compose.sees("Who controls Lodor?")
        compose.tapButton("Nobody")
        compose.sees("Lodor elected")
    }

    @Test
    fun `another outcome is still being looked for`() {
        show {
            openAgenda("Test election", outcome = AgendaOutcome.ElectPlanet)
            vote(Choice.Named("Jord"), 3)
            repeat(2) { abstain() }
        }
        compose.tapButton("Another outcome")
        field().performScrollTo().performTextInput("Lodor")
        destroy()
        field().assertTextContains("Lodor")
    }

    @Test
    fun `what is counted at the table stays open with the name typed`() {
        show { openCard("holy_planet_of_ixth") }
        compose.tap("Counted at the table")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Lodor")
        destroy()
        inSheet("Record Lodor").performClick()
        destroy()
        compose.onNodeWithText("Who controls Lodor?").assertIsDisplayed()
    }
}
