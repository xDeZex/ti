package orrery.app.ui.agenda

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertGrouped
import orrery.app.assertInReach
import orrery.app.assertOneBrass
import orrery.app.assertWhole
import orrery.app.cover
import orrery.app.typeOnPhone
import orrery.app.ui.design.Brass
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.agendaCards
import orrery.game.agenda.openAgenda
import orrery.game.agenda.playRider
import orrery.game.setup.editRuleset
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider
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

    private lateinit var activity: ComponentActivity

    private val keyboard = object : SoftwareKeyboardController {
        override fun show() = Unit

        override fun hide() = view.cover()
    }

    private fun show(play: Script) {
        val app = Device().start(play)
        compose.setContent {
            view = LocalView.current
            activity = LocalActivity.current as ComponentActivity
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) { Shell(app) }
        }
    }

    private fun systemBack() = compose.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }

    /** At most one brass button, and nothing to tap on the bare background. */
    private fun assertRules() {
        compose.assertOneBrass()
        compose.assertGrouped()
    }

    /** Opens an agenda that has no card, under the name that is typed. */
    private fun openUnlisted() {
        tap("Agenda not listed")
        press("Open agenda")
    }

    /** No brass button anywhere. */
    private fun assertNoBrass() = compose.onNode(SemanticsMatcher.keyIsDefined(Brass)).assertDoesNotExist()

    private fun assertBrass(text: String) = compose.onNode(SemanticsMatcher.keyIsDefined(Brass) and hasText(text))
        .assertIsDisplayed()

    /** A side or a seat to vote for. */
    private fun choose(text: String) = compose.onNode(hasText(text) and isSelectable()).performScrollTo().performClick()

    private fun type(label: String, text: String) =
        compose.onNodeWithText(label).performScrollTo().performTextInput(text)

    /** The ballot behind a sheet has the same words, so what stands in the sheet is looked for there. */
    private fun sheet(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo()

    /** The act of a sheet, which is there without scrolling. */
    private fun sheetAct(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog())).assertInReach()

    private fun back() {
        compose.waitForIdle()
        compose.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
    }

    private fun noSheet() = compose.onNode(isDialog()).assertDoesNotExist()

    private fun changeVote(name: String) {
        compose.onNodeWithContentDescription("More: $name").performScrollTo().performClick()
        compose.onNodeWithText("Change vote").performClick()
    }

    /** Three seats and an agenda, with what [play] adds. */
    private fun motion(play: Script.() -> Unit = {}) = game(seats = 3) {
        agendaPhase()
        openAgenda("Test motion")
        play()
    }

    private fun sees(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    /** The undo bar stands outside the scrolling pane. */
    private fun tapBar(verb: String) = compose.onNodeWithText("$verb:", substring = true).performClick()

    @Test
    fun `an agenda is voted through, its outcome recorded, undone and redone`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Test motion")
        openUnlisted()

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
        sees("For wins")
        sees("Second agenda")

        tapBar("Undo")
        pinned("Record For").assertIsDisplayed()
        tapBar("Redo")
        sees("For wins")
    }

    @Test
    fun `without votes the speaker decides, and after two agendas the round can end`() {
        show(game(seats = 3) { agendaPhase() })
        sees("First agenda")
        for (outcome in listOf("For", "Against")) {
            openUnlisted()
            repeat(3) { pinned("Abstain").performClick() }
            compose.onNodeWithText("No votes: Anna, the speaker, decides").assertIsDisplayed()
            assertNoBrass()
            assertRules()
            tap("Record $outcome")
        }
        sees("Agendas done")
        sees("Agenda 1")
        sees("For wins")
        sees("Agenda 2")
        sees("Against wins")
        compose.onNodeWithText("Card or name").assertDoesNotExist()
        compose.onNodeWithText("Leave early").assertDoesNotExist()
        assertBrass("Start round 2")
        assertRules()
        press("Start round 2")
        compose.onNodeWithText("Anna picks").assertIsDisplayed()
    }

    @Test
    fun `the outcome just recorded is the first card, above the next search`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
                resolve(Choice.Player(BEN))
            },
        )
        val card = compose.onNodeWithText("Ben elected").assertIsDisplayed().getBoundsInRoot()
        val search = compose.onNodeWithText("Card or name").getBoundsInRoot()
        assertTrue(card.bottom <= search.top)
        compose.onNodeWithText("Second agenda").assertIsDisplayed()
        compose.onNodeWithText("Decided this round").assertDoesNotExist()
        assertRules()
    }

    @Test
    fun `another agenda brings the search back, and back closes it`() {
        show(twoDone())
        compose.onNodeWithText("Decided this round").assertDoesNotExist()
        tap("Another agenda")
        compose.onNodeWithText("Card or name").assertIsDisplayed()
        compose.onNodeWithText("Second motion").assertIsDisplayed()
        compose.onNodeWithText("Decided this round").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Find the agenda that was read out").assertIsDisplayed()
        assertNoBrass()
        assertRules()
        type("Card or name", "Minister of War")
        assertBrass("Open Minister of War")
        systemBack()
        sees("Agendas done")
        assertBrass("Start round 2")

        tap("Another agenda")
        compose.onNodeWithContentDescription("Close").performClick()
        sees("Agendas done")
    }

    @Test
    fun `the form of an agenda that is not listed closes with back and keeps what was typed`() {
        show(game(seats = 3) { agendaPhase() })
        type("Card or name", "House rule")
        tap("Agenda not listed")
        compose.onNodeWithText("House rule").assertIsDisplayed()
        listOf("Law", "Directive", "For/Against", "A player", "A planet or name").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        assertBrass("Open agenda")
        assertRules()
        systemBack()
        compose.onNodeWithText("Open agenda").assertDoesNotExist()
        sees("First agenda")
        compose.onNodeWithText("House rule").assertExists()
        assertRules()
    }

    @Test
    fun `no brass while nothing is found`() {
        show(game(seats = 3) { agendaPhase() })
        assertNoBrass()
        type("Card or name", "House rule")
        assertNoBrass()
        compose.onNodeWithText("Find the agenda that was read out").assertIsDisplayed()
        assertRules()
    }

    private fun twoDone() = game(seats = 3) {
        agendaPhase()
        openAgenda("First motion")
        resolve(Choice.For)
        openAgenda("Second motion")
        resolve(Choice.Against)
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
        sees("Tie, 3 to 3")
        assertNoBrass()
        assertRules()
        tap("Record Against")
        sees("Test motion")
        sees("Against wins")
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
    fun `an open card keeps its text when its box is taken out of the game`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            agendaPhase()
            openCard("articles_war")
            act { editRuleset(BASE_GAME) }
        }
        show(play)
        sees(CATALOG.agendas.single { it.id.value == "articles_war" }.summary)
    }

    @Test
    fun `beside a card that was found the typed text opens without it, and says so`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Minister")
        sees("Open “Minister” without a card")
        compose.assertGrouped()
        openUnlisted()
        val open = app.session.state.value?.game?.agenda?.open
        assertEquals("Minister", open?.name)
        assertNull(open?.card)
    }

    @Test
    fun `a name no card has opens as it is`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "House rule")
        openUnlisted()
        assertEquals("House rule", app.session.state.value?.game?.agenda?.open?.name)
    }

    @Test
    fun `a player is elected`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        tap("Agenda not listed")
        tap("A player")
        press("Open agenda")
        choose("Ben")
        tap("2")
        pinned("Cast").performClick()
        sees("Ben 2")
        repeat(2) { pinned("Abstain").performClick() }
        sees("Ben wins with 2")
        compose.assertOneBrass()
        compose.assertGrouped()
        press("Record Ben")
        sees("Ben elected")
    }

    @Test
    fun `a name is typed once and tapped by the next voter`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        tap("Agenda not listed")
        tap("A planet or name")
        press("Open agenda")
        type("Name", "Jord")
        tap("2")
        pinned("Cast").performClick()
        choose("Jord")
        tap("3")
        pinned("Cast").performClick()
        sees("Jord 5")
        pinned("Abstain").performClick()
        press("Record Jord")
        sees("Jord elected")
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
    fun `a cast vote is changed from its menu, in a sheet`() {
        show(motion { vote(Choice.For, 3) })
        assertRules()
        changeVote("Ben")
        compose.onNodeWithText("Ben changes the vote").assertIsDisplayed()
        assertRules()
        sheet("Clear").performClick()
        sheet("5").performClick()
        sheetAct("Cast").performClick()
        noSheet()
        sees("For 5")
        sees("Cleo votes")
        changeVote("Ben")
        sheetAct("Abstain").performClick()
        noSheet()
        sees("For 0")
        sees("abstains")
    }

    @Test
    fun `a vote left as it was closes the sheet`() {
        show(motion { vote(Choice.For, 3) })
        changeVote("Ben")
        sheetAct("Cast").performClick()
        noSheet()
        sees("For 3")
    }

    @Test
    fun `a vote changed only in the case of its name closes the sheet`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion", outcome = AgendaOutcome.ElectPlanet)
                vote(Choice.Named("Jord"), 3)
            },
        )
        changeVote("Ben")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performScrollTo().performTextInput("jord")
        sheetAct("Cast").performClick()
        noSheet()
        sees("Cleo votes")
    }

    @Test
    fun `a rider the seat already has closes the sheet`() {
        show(motion { rider(CLEO, Choice.For, bars = true) })
        tap("Rider or prediction")
        sheet("Cleo").performClick()
        sheet("For").performClick()
        sheetAct("Add").performClick()
        noSheet()
    }

    @Test
    fun `back and the cross close a correction and stay on the ballot`() {
        show(motion { vote(Choice.For, 3) })
        changeVote("Ben")
        sheet("5").performClick()
        back()
        noSheet()
        sees("Cleo votes")
        changeVote("Ben")
        compose.onNodeWithContentDescription("Close").performClick()
        noSheet()
        sees("For 3")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a cast vote is changed from the voting order`() {
        show(motion { vote(Choice.For, 3) })
        compose.onNodeWithText("Votes so far").assertDoesNotExist()
        assertRules()
        changeVote("Ben")
        assertRules()
        sheet("Against").performClick()
        sheetAct("Cast").performClick()
        noSheet()
        compose.onNodeWithText("3 Against").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the result leaves the votes and their menu to the voting order`() {
        show(
            motion {
                vote(Choice.For, 3)
                vote(Choice.Against, 1)
                abstain()
            },
        )
        compose.onNodeWithText("3 For").assertIsDisplayed()
        assertRules()
        changeVote("Ben")
        sheetAct("Abstain").performClick()
        noSheet()
        assertBrass("Record Against")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a tie has no group of votes, which would be empty`() {
        show(
            motion {
                vote(Choice.For, 3)
                vote(Choice.Against, 3)
                abstain()
            },
        )
        sees("Record For")
        compose.onNodeWithText("Votes").assertDoesNotExist()
        assertRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the table view of a tablet has no side pane, so its ballot has the votes`() {
        val app = Device().start(motion { vote(Choice.For, 3) }, Screen.Table)
        compose.setContent { Shell(app) }
        sees("Votes so far")
        changeVote("Ben")
        sheet("Against").performClick()
        sheetAct("Cast").performClick()
        noSheet()
        sees("3 Against")
    }

    @Test
    fun `an election asks for whom, and the ballot names who still votes`() {
        show(sixVoting(AgendaOutcome.ElectPlayer))
        sees("Vote for whom?")
        sees("Anna (speaker)")
        assertRules()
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
        sees("For wins, 3 to 0")
        compose.assertOneBrass()
        compose.assertGrouped()
        compose.onNodeWithText("Record Against").assertDoesNotExist()
        tap("Another outcome")
        compose.assertOneBrass()
        compose.assertGrouped()
        tap("Record Against")
        sees("Test motion")
        sees("Against wins")
    }

    @Test
    fun `back closes the other outcomes`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
                vote(Choice.For, 3)
                abstain()
                abstain()
            },
        )
        tap("Another outcome")
        sees("Record Against")
        systemBack()
        compose.onNodeWithText("Record Against").assertDoesNotExist()
        pinned("Record For").assertIsDisplayed()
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
        assertRules()
        sheet("Cleo").performClick()
        sheet("Against").performClick()
        sheet("Imperial Rider").performClick()
        sheetAct("Add").performClick()
        noSheet()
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
        sheet("Ben").performClick()
        sheet("For").performClick()
        sheetAct("Add").performClick()
        sees("Cleo votes")
        sees("Ben played a rider and cannot vote on this agenda.")
        assertRules()
        tap("Ben votes anyway")
        assertRules()
        sheet("For").performClick()
        sheet("4").performClick()
        sheetAct("Cast").performClick()
        compose.onNodeWithText("Anyway").performClick()
        noSheet()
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
        sheet("Ben").performClick()
        sheet("For").performClick()
        sheet("Prediction only").performClick()
        sheetAct("Add").performClick()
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
        val ballot = ShadowDialog.getLatestDialog()
        sheet("For").performClick()
        sheet("4").performClick()
        sheetAct("Cast").performClick()
        // In a window opened after the sheet's, so above it: in the screen's own it would be covered.
        compose.onNode(hasText("Anyway") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        assertNotSame(ballot, ShadowDialog.getLatestDialog())
        assertRules()
        // Held back: back and Cancel keep the vote as typed.
        back()
        compose.onNodeWithText("Anyway").assertDoesNotExist()
        sheetAct("Cast").performClick()
        compose.onNodeWithText("Cancel").performClick()
        sheetAct("Cast").assertIsEnabled().performClick()
        compose.onNodeWithText("Anyway").performClick()
        noSheet()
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
        sees("Second agenda")
        compose.assertOneBrass()
        compose.assertGrouped()
        press("Vote again on Fleet Regulations")
        repeat(3) { pinned("Abstain").performClick() }
        tap("Record Against")
        compose.onNodeWithText("Vote again on Fleet Regulations").assertDoesNotExist()
        // Miscount was the second agenda of the two, and its second vote does not make a third.
        sees("Agendas done")
        compose.assertOneBrass()
        compose.assertGrouped()
        assertEquals(emptyList(), app.session.state.value?.game?.agenda?.laws.orEmpty())
    }

    @Test
    fun `the controller of an elected planet is asked for and scores`() {
        show(
            game(seats = 3) {
                agendaPhase()
                openCard("holy_planet_of_ixth")
            },
        )
        type("Name", "Lodor")
        tap("2")
        pinned("Cast").performClick()
        repeat(2) { pinned("Abstain").performClick() }
        press("Record Lodor")
        sees("Who controls Lodor?")
        compose.onNodeWithText("Nobody").assertIsDisplayed()
        assertNoBrass()
        compose.assertGrouped()
        compose.onNodeWithText("Back").assertDoesNotExist()
        systemBack()
        compose.onNodeWithText("Who controls Lodor?").assertDoesNotExist()
        press("Record Lodor")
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
        compose.onNodeWithText("Vote for whom?").assertWhole()
        compose.onNodeWithText("No votes yet").assertWhole()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `nor does one for one of eight`() {
        val eight = game(seats = 8) {
            agendaPhase()
            act { openAgenda("Test motion", AgendaType.Law, AgendaOutcome.ElectPlayer) }
        }
        show(eight)
        ballotInReach(*eight.state.setup.seats.map { it.name }.toTypedArray())
    }

    private fun ballotInReach(vararg choices: String) {
        // The bars of a 10" tablet.
        compose.runOnIdle { view.cover(top = 36, bottom = 48) }
        assertRules()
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

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `on a phone on its side the number pad and Cast are in reach`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        assertRules()
        assertPadInReach()
        pinned("Cast").assertInReach()
        pinned("Abstain").assertInReach()
        pinned("For").assertInReach()
        pinned("Against").assertInReach()
    }

    @Test
    fun `on a phone a choice brings the number pad in reach, and the next voter the top`() {
        show(
            game(seats = 8) {
                agendaPhase()
                openCard("minister_war")
                act { playRider(CLEO, Choice.Player(BEN)) }
            },
        )
        compose.onNode(hasText("Ben") and isSelectable()).assertInReach().performClick()
        assertPadInReach()
        pinned("3").performClick()
        press("Cast")
        compose.onNodeWithText("Cleo votes").assertWhole()
        compose.onNodeWithText("Ben 3").assertWhole()
    }

    private fun assertPadInReach() =
        (listOf("Clear", "Delete") + (0..9).map { "$it" }).forEach { pinned(it).assertInReach() }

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
        sheetAct("Add").assertIsNotEnabled()
        sheet("Cleo").performClick()
        sheetAct("Add").assertIsNotEnabled()
        sheet("Against").performClick()
        sheetAct("Add").assertIsEnabled()
        assertRules()
    }

    @Test
    fun `back and the cross close the rider and stay on the ballot`() {
        show(motion())
        tap("Rider or prediction")
        back()
        noSheet()
        sees("Ben votes")
        tap("Rider or prediction")
        compose.onNodeWithContentDescription("Close").performClick()
        noSheet()
        sees("Rider or prediction")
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
