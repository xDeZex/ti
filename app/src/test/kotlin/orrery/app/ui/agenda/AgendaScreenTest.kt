package orrery.app.ui.agenda

import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertInReach
import orrery.app.assertOneBrass
import orrery.app.cover
import orrery.app.typeOnPhone
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.agendaCards
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.vote

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AgendaScreenTest {
    @get:Rule
    val compose = createComposeRule()

    /** A button, not the field or the line of text that says the same. */
    private fun tap(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and !hasSetTextAction()).performScrollTo().performClick()

    /** A button that stands below the scrolling pane. */
    private fun pinned(text: String) = compose.onNode(hasText(text) and hasClickAction())

    /** The act in the dock. */
    private fun press(text: String) = pinned(text).assertIsDisplayed().performClick()

    private lateinit var view: View

    private val keyboard = object : SoftwareKeyboardController {
        override fun show() = Unit

        override fun hide() = view.cover()
    }

    private fun show(play: Script) {
        val app = Device().start(play)
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) { Shell(app) }
        }
    }

    /** A side or a seat to vote for. */
    private fun choose(text: String) = compose.onNode(hasText(text) and isSelectable()).performScrollTo().performClick()

    private fun type(label: String, text: String) =
        compose.onNodeWithText(label).performScrollTo().performTextInput(text)

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    /** The undo bar stands outside the scrolling pane. */
    private fun tapBar(verb: String) = compose.onNodeWithText("$verb:", substring = true).performClick()

    @Test
    fun `an agenda is voted through, its outcome recorded, undone and redone`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Test motion")
        press("Open agenda")

        tap("For")
        tap("3")
        pinned("Cast").performClick()
        sees("For 3")

        tap("Against")
        tap("2")
        pinned("Cast").performClick()
        sees("Against 2")

        pinned("Abstain").performClick()
        press("Record For")
        sees("Test motion: For")
        sees("Agenda 2")

        tapBar("Undo")
        pinned("Record For").assertIsDisplayed()
        tapBar("Redo")
        sees("Test motion: For")
    }

    @Test
    fun `without votes the speaker decides, and after two agendas the round can end`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        for (outcome in listOf("For", "Against")) {
            tap("Open agenda")
            repeat(3) { pinned("Abstain").performClick() }
            sees("No majority: Anna, the speaker, decides")
            tap("Speaker: $outcome")
        }
        sees("Agenda 1: For")
        sees("Agenda 2: Against")
        press("Start round 2")
        compose.onNodeWithText("Anna picks").assertIsDisplayed()
    }

    @Test
    fun `before the second agenda the next round is a row at the end of the screen`() {
        show(game(seats = 3) { agendaPhase() })
        compose.onNodeWithText("Find the agenda that was read out").assertIsDisplayed()
        tap("Start round 2")
        compose.onNodeWithText("Anna picks").assertIsDisplayed()
    }

    @Test
    fun `the only card found opens from the dock`() {
        show(game(seats = 3) { agendaPhase() })
        type("Card or name", "Minister of War")
        press("Open Minister of War")
        sees("Ben votes")
        compose.assertOneBrass()
    }

    @Test
    fun `the ballot says what it waits for`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        compose.onNodeWithText("Choose an outcome").assertIsDisplayed()
        tap("For")
        compose.onNodeWithText("Enter the votes").assertIsDisplayed()
        tap("3")
        compose.onNodeWithText("Enter the votes").assertDoesNotExist()
        compose.assertOneBrass()
    }

    @Test
    fun `a tie waits for the speaker, with nothing in the dock`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
                vote(Choice.For, 3)
                vote(Choice.Against, 3)
                abstain()
            },
        )
        compose.onNodeWithText("Tie: Anna, the speaker, decides").assertIsDisplayed()
        tap("Speaker: Against")
        sees("Test motion: Against")
    }

    @Test
    fun `a card is found by typing and opens with its summary`() {
        val play = game(seats = 3) { agendaPhase() }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        type("Card or name", "Minister of War")
        tap("Minister of War")
        sees(play.state.agendaCards("Minister of War").first().summary)
    }

    @Test
    fun `beside a card that was found the typed text opens without it, and says so`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Minister")
        compose.onNodeWithText("Open agenda").assertDoesNotExist()
        tap("Open without a card")
        val open = app.session.state.value?.game?.agenda?.open
        assertEquals("Minister", open?.name)
        assertNull(open?.card)
    }

    @Test
    fun `a name no card has opens as it is`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "House rule")
        compose.onNodeWithText("Open without a card").assertDoesNotExist()
        press("Open agenda")
        assertEquals("House rule", app.session.state.value?.game?.agenda?.open?.name)
    }

    @Test
    fun `a player is elected`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        tap("A player")
        tap("Open agenda")
        choose("Ben")
        tap("2")
        pinned("Cast").performClick()
        sees("Ben 2")
        repeat(2) { pinned("Abstain").performClick() }
        press("Record Ben")
        sees("Agenda 1: Ben")
    }

    @Test
    fun `a name is typed once and tapped by the next voter`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        tap("A planet or name")
        tap("Open agenda")
        type("Name", "Jord")
        tap("2")
        pinned("Cast").performClick()
        choose("Jord")
        tap("3")
        pinned("Cast").performClick()
        sees("Jord 5")
        pinned("Abstain").performClick()
        press("Record Jord")
        sees("Agenda 1: Jord")
    }

    @Test
    fun `two quick taps on Cast cannot vote for two seats`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        tap("For")
        tap("3")
        val cast = pinned("Cast")
        // No frame between the taps, so the second lands on the ballot the first one was cast from.
        compose.mainClock.autoAdvance = false
        cast.performClick()
        cast.performClick()
        compose.mainClock.autoAdvance = true

        sees("For 3")
        sees("Cleo votes")
        val votes = app.session.state.value?.game?.agenda?.open?.votes.orEmpty()
        assertEquals(listOf(BEN), votes.map { it.seat })
    }

    @Test
    fun `a tap on a cast vote opens it again, and more can be added`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        tap("For")
        tap("3")
        pinned("Cast").performClick()
        tap("Ben: 3 For")
        sees("Ben changes the vote")
        tap("Clear")
        tap("5")
        pinned("Cast").performClick()
        sees("For 5")
        sees("Cleo votes")
        tap("Ben: 5 For")
        pinned("Abstain").performClick()
        sees("For 0")
        sees("Ben: abstains")
    }

    @Test
    fun `an outcome the votes do not lead to can be recorded all the same`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
                vote(Choice.For, 3)
                abstain()
                abstain()
            },
        )
        compose.setContent { Shell(app) }
        pinned("Record For").assertIsDisplayed()
        tap("Another outcome")
        tap("Record Against")
        sees("Test motion: Against")
    }

    @Test
    fun `a rider is played before the first vote and stays listed`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        tap("Rider or prediction")
        choose("Cleo")
        choose("Against")
        tap("Imperial Rider")
        press("Add")
        compose.onNodeWithText("Cleo predicts Against", substring = true).performScrollTo().assertIsDisplayed()

        tap("For")
        tap("3")
        pinned("Cast").performClick()
        compose.onNodeWithText("Rider or prediction").assertDoesNotExist()
    }

    @Test
    fun `a seat that played a rider is not asked to vote, but can`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        tap("Rider or prediction")
        choose("Ben")
        choose("For")
        press("Add")
        sees("Cleo votes")
        sees("Ben played a rider and cannot vote on this agenda.")
        tap("Ben votes anyway")
        tap("For")
        tap("4")
        pinned("Cast").performClick()
        compose.onNodeWithText("Anyway").performClick()
        sees("For 4")
    }

    @Test
    fun `a prediction only leaves the seat its vote`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        tap("Rider or prediction")
        choose("Ben")
        choose("For")
        tap("Prediction only")
        press("Add")
        sees("Ben votes")
    }

    @Test
    fun `a faction that does not vote can vote anyway`() {
        val app = Device().start(
            withNekro(3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        sees("Ben's faction does not vote on agendas.")
        tap("Ben votes anyway")
        tap("For")
        tap("4")
        pinned("Cast").performClick()
        // Held back: cancelling keeps the vote as typed.
        compose.onNodeWithText("Cancel").performClick()
        pinned("Cast").performClick()
        compose.onNodeWithText("Anyway").performClick()
        sees("For 4")
        compose.onNodeWithText("Ben votes anyway").assertDoesNotExist()
    }

    @Test
    fun `after Miscount the second vote is the next thing offered`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openCard("regulations")
                resolve(Choice.For)
                openCard("miscount")
                resolve(Choice.Named("Fleet Regulations"))
            },
        )
        compose.setContent { Shell(app) }
        press("Vote again on Fleet Regulations")
        repeat(3) { pinned("Abstain").performClick() }
        tap("Speaker: Against")
        compose.onNodeWithText("Vote again on Fleet Regulations").assertDoesNotExist()
        // Miscount was the second agenda of the two, and its second vote does not make a third.
        sees("Agenda 3")
        assertEquals(emptyList(), app.session.state.value?.game?.agenda?.laws.orEmpty())
    }

    @Test
    fun `the controller of an elected planet is asked for and scores`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openCard("holy_planet_of_ixth")
            },
        )
        compose.setContent { Shell(app) }
        type("Name", "Lodor")
        tap("2")
        pinned("Cast").performClick()
        repeat(2) { pinned("Abstain").performClick() }
        press("Record Lodor")
        sees("Who controls Lodor?")
        choose("Ben")
        compose.onNodeWithText("Score").performClick()
        compose.onNodeWithContentDescription("Ben has 1").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a vote for or against needs no scrolling`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        ballotInReach("For", "Against")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a vote for one of six players needs no scrolling`() {
        show(sixVoting(AgendaOutcome.ElectPlayer))
        ballotInReach("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn")
    }

    private fun ballotInReach(vararg choices: String) {
        // The bars of a 10" tablet.
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        choices.forEach { compose.onNode(hasText(it) and isSelectable()).assertInReach() }
        (listOf("Clear", "Delete", "Cast", "Abstain", "Rider or prediction") + (0..9).map { "$it" }).forEach {
            pinned(it).assertInReach()
        }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a faction that does not vote can be made to without scrolling`() {
        show(
            withNekro(6) {
                agendaPhase()
                openCard("minister_war")
                vote(Choice.Player(ANNA), 3)
                vote(Choice.Player(ANNA), 2)
            },
        )
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        pinned("Ben votes anyway").assertInReach()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet so can a seat that played a rider, before the first vote`() {
        show(
            game(seats = 6) {
                agendaPhase()
                openCard("minister_war")
                act { playRider(CLEO, Choice.Player(BEN), true) }
            },
        )
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        pinned("Cleo votes anyway").assertInReach()
        pinned("Rider or prediction").assertInReach()
    }

    @Test
    fun `on a phone Cast and Abstain are in reach whoever is elected`() {
        show(sixVoting(AgendaOutcome.ElectPlayer))
        pinned("Cast").assertInReach()
        pinned("Abstain").assertInReach()
    }

    private fun sixVoting(kind: AgendaOutcome) = game(seats = 6) {
        agendaPhase()
        act { openAgenda("Test motion", AgendaType.Law, kind) }
    }

    @Test
    fun `Cast waits for a choice and a number`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        pinned("Cast").assertIsNotEnabled()
        tap("For")
        pinned("Cast").assertIsNotEnabled()
        tap("3")
        pinned("Cast").assertIsEnabled()
    }

    @Test
    fun `a rider is added once it has a player and an outcome`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        tap("Rider or prediction")
        pinned("Add").assertIsNotEnabled()
        choose("Cleo")
        pinned("Add").assertIsNotEnabled()
        choose("Against")
        pinned("Add").assertIsEnabled()
    }

    @Test
    fun `the way to the next round makes room for the keyboard`() {
        show(game(seats = 3) { agendaPhase() })
        type("Card or name", "Minister")
        compose.runOnIdle { view.typeOnPhone() }
        compose.onNodeWithText("Start round 2").assertDoesNotExist()
        compose.runOnIdle { view.cover() }
        sees("Start round 2")
    }

    @Test
    fun `on a phone the keyboard makes way for the votes once a name is tapped`() {
        nameTyped { view.typeOnPhone() }
        tap("2")
        castForLodor()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does on a tablet`() {
        nameTyped { view.cover(top = 36, bottom = 48, keyboard = 552) }
        pinned("2").assertInReach().performClick()
        castForLodor()
    }

    private fun nameTyped(raiseKeyboard: () -> Unit) {
        show(sixVoting(AgendaOutcome.ElectPlanet))
        type("Name", "Lod")
        compose.runOnIdle(raiseKeyboard)
        compose.onNodeWithText("Abstain").assertDoesNotExist()
        compose.onNodeWithText("Lod").assertIsDisplayed()
        tap("Lodor")
    }

    private fun castForLodor() {
        pinned("Cast").assertInReach().performClick()
        sees("Lodor 2")
    }
}
