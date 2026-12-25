package orrery.app.ui.agenda

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.cover
import orrery.app.pinned
import orrery.app.sees
import orrery.app.tap
import orrery.app.tapAsShown
import orrery.app.tapButton
import orrery.app.typeOnPhone
import orrery.app.ui.design.Brass
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.agenda.agendaCards
import orrery.game.agenda.agendasThisRound
import orrery.game.agenda.laws
import orrery.game.agenda.openAgenda
import orrery.game.agenda.openCard
import orrery.game.agenda.playRider
import orrery.game.agenda.resolveAgenda
import orrery.game.round.speaker
import orrery.game.score.points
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

    /** The act in the dock. */
    private fun press(text: String) = compose.pinned(text).assertIsDisplayed().performClick()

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

    /** Opens an agenda that has no card, under the name that is typed. */
    private fun openUnlisted() {
        compose.tapButton("Agenda not listed")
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

    /** The undo bar stands outside the scrolling pane. */
    private fun tapBar(verb: String) = compose.onNodeWithText("$verb:", substring = true).performClick()

    @Test
    fun `an outcome counted at the table is recorded without a vote`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openCard("arms_reduction")
            },
            Screen.Now,
        )
        compose.setContent { Shell(app) }
        compose.tap("Counted at the table")
        compose.assertScreenRules()
        compose.tapAsShown("Record Against")
        compose.sees("Against wins")
        compose.onNodeWithText("Second agenda").assertExists()
    }

    @Test
    fun `an elected planet that gives a point asks for its holder there too`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openCard("holy_planet_of_ixth")
            },
            Screen.Now,
        )
        compose.setContent { Shell(app) }
        compose.tap("Counted at the table")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Mecatol Rex")
        compose.onNodeWithText("Record Mecatol Rex").performScrollTo().performClick()
        compose.onNodeWithText("Who controls Mecatol Rex?").assertIsDisplayed()
        compose.onNode(hasText("Ben") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals(1, app.session.state.value!!.game.points(BEN)) }
    }

    @Test
    fun `votes that are entered, or that the card itself looks at, leave no way around them`() {
        val votes = game(seats = 3) {
            agendaPhase()
            openCard("arms_reduction")
            vote(Choice.For, 2)
        }
        val mutiny = game(seats = 3) {
            agendaPhase()
            openCard("mutiny")
        }
        var play by mutableStateOf(votes)
        compose.setContent { key(play) { Shell(remember { Device().start(play, Screen.Now) }) } }
        compose.onNodeWithText("Counted at the table").assertDoesNotExist()
        compose.runOnIdle { play = mutiny }
        compose.onNodeWithText("Rider or prediction").assertExists()
        compose.onNodeWithText("Counted at the table").assertDoesNotExist()
    }

    @Test
    fun `what a decided card does stays in sight after the vote, for the newest`() {
        val play = game(seats = 3) {
            agendaPhase()
            openCard("arms_reduction")
            resolve(Choice.For)
        }
        val told = checkNotNull(play.state.openCard(play.state.agendasThisRound().single().agenda)).summary
        val app = Device().start(play, Screen.Now)
        compose.setContent { Shell(app) }
        compose.sees(told)
    }

    @Test
    fun `an agenda is voted through, its outcome recorded, undone and redone`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Test motion")
        openUnlisted()

        compose.tapButton("For")
        compose.tapButton("3")
        compose.pinned("Cast").performClick()
        compose.sees("For 3")

        compose.tapButton("Against")
        compose.tapButton("2")
        compose.pinned("Cast").performClick()
        compose.sees("Against 2")

        compose.pinned("Abstain").performClick()
        press("Record For")
        compose.sees("For wins")
        compose.sees("Second agenda")

        tapBar("Undo")
        compose.pinned("Record For").assertIsDisplayed()
        tapBar("Redo")
        compose.sees("For wins")
    }

    @Test
    fun `without votes the speaker decides, and after two agendas the round can end`() {
        show(game(seats = 3) { agendaPhase() })
        compose.sees("First agenda")
        for (outcome in listOf("For", "Against")) {
            openUnlisted()
            repeat(3) { compose.pinned("Abstain").performClick() }
            compose.onNodeWithText("No votes: Anna, the speaker, decides").assertIsDisplayed()
            assertNoBrass()
            compose.assertScreenRules()
            compose.tapButton("Record $outcome")
        }
        compose.sees("Agendas done")
        compose.sees("Agenda 1")
        compose.sees("For wins")
        compose.sees("Agenda 2")
        compose.sees("Against wins")
        compose.onNodeWithText("Card or name").assertDoesNotExist()
        compose.onNodeWithText("Skip ahead").assertDoesNotExist()
        assertBrass("Start round 2")
        compose.assertScreenRules()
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
        compose.assertScreenRules()
    }

    @Test
    fun `another agenda brings the search back, and back closes it`() {
        show(twoDone())
        compose.onNodeWithText("Decided this round").assertDoesNotExist()
        compose.tapButton("Another agenda")
        compose.onNodeWithText("Card or name").assertIsDisplayed()
        compose.onNodeWithText("Second motion").assertIsDisplayed()
        compose.onNodeWithText("Decided this round").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Find the agenda that was read out").assertIsDisplayed()
        assertNoBrass()
        compose.assertScreenRules()
        type("Card or name", "Minister of War")
        assertBrass("Open Minister of War")
        systemBack()
        compose.sees("Agendas done")
        assertBrass("Start round 2")

        compose.tapButton("Another agenda")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.sees("Agendas done")
    }

    @Test
    fun `the form of an agenda that is not listed closes with back and keeps what was typed`() {
        show(game(seats = 3) { agendaPhase() })
        type("Card or name", "House rule")
        compose.tapButton("Agenda not listed")
        compose.onNodeWithText("House rule").assertIsDisplayed()
        listOf("Law", "Directive", "For/Against", "A player", "A planet or name").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        assertBrass("Open agenda")
        compose.assertScreenRules()
        systemBack()
        compose.onNodeWithText("Open agenda").assertDoesNotExist()
        compose.sees("First agenda")
        compose.onNodeWithText("House rule").assertExists()
        compose.assertScreenRules()
    }

    @Test
    fun `no brass while nothing is found`() {
        show(game(seats = 3) { agendaPhase() })
        assertNoBrass()
        type("Card or name", "House rule")
        assertNoBrass()
        compose.onNodeWithText("Find the agenda that was read out").assertIsDisplayed()
        compose.assertScreenRules()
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
        compose.sees("Ben votes")
        compose.assertOneBrass()
    }

    @Test
    fun `the ballot says what it waits for`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        compose.onNodeWithText("Choose an outcome").assertIsDisplayed()
        compose.tapButton("For")
        compose.onNodeWithText("Enter the votes").assertIsDisplayed()
        compose.tapButton("3")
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
        compose.sees("Tie, 3 to 3")
        assertNoBrass()
        compose.assertScreenRules()
        compose.tapButton("Record Against")
        compose.sees("Test motion")
        compose.sees("Against wins")
    }

    @Test
    fun `a card is found by typing and opens with its summary`() {
        val play = game(seats = 3) { agendaPhase() }
        val app = Device().start(play)
        compose.setContent { Shell(app) }
        type("Card or name", "Minister of War")
        compose.tapButton("Minister of War")
        compose.sees(play.state.agendaCards("Minister of War").first().summary)
    }

    @Test
    fun `an open card keeps its text when its box is taken out of the game`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            agendaPhase()
            openCard("articles_war")
            act { editRuleset(BASE_GAME) }
        }
        show(play)
        compose.sees(CATALOG.agendas.single { it.id.value == "articles_war" }.summary)
    }

    @Test
    fun `beside a card that was found the typed text opens without it, and says so`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        type("Card or name", "Minister")
        compose.sees("Open “Minister” without a card")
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
        compose.tapButton("Agenda not listed")
        compose.tapButton("A player")
        press("Open agenda")
        choose("Ben")
        compose.tapButton("2")
        compose.pinned("Cast").performClick()
        compose.sees("Ben 2")
        repeat(2) { compose.pinned("Abstain").performClick() }
        compose.sees("Ben wins with 2")
        compose.assertScreenRules()
        press("Record Ben")
        compose.sees("Ben elected")
    }

    @Test
    fun `a name is typed once and tapped by the next voter`() {
        val app = Device().start(game(seats = 3) { agendaPhase() })
        compose.setContent { Shell(app) }
        compose.tapButton("Agenda not listed")
        compose.tapButton("A planet or name")
        press("Open agenda")
        type("Name", "Jord")
        compose.tapButton("2")
        compose.pinned("Cast").performClick()
        choose("Jord")
        compose.tapButton("3")
        compose.pinned("Cast").performClick()
        compose.sees("Jord 5")
        compose.pinned("Abstain").performClick()
        press("Record Jord")
        compose.sees("Jord elected")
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
        compose.tapButton("For")
        compose.tapButton("3")
        val cast = compose.pinned("Cast")
        // No frame between the taps, so the second lands on the ballot the first one was cast from.
        compose.mainClock.autoAdvance = false
        cast.performClick()
        cast.performClick()
        compose.mainClock.autoAdvance = true

        compose.sees("For 3")
        compose.sees("Cleo votes")
        val votes = app.session.state.value?.game?.agenda?.open?.votes.orEmpty()
        assertEquals(listOf(BEN), votes.map { it.seat })
    }

    @Test
    fun `a cast vote is changed from its menu, in a sheet`() {
        show(motion { vote(Choice.For, 3) })
        compose.assertScreenRules()
        changeVote("Ben")
        compose.onNodeWithText("Ben changes the vote").assertIsDisplayed()
        compose.assertScreenRules()
        sheet("Clear").performClick()
        sheet("5").performClick()
        sheetAct("Cast").performClick()
        noSheet()
        compose.sees("For 5")
        compose.sees("Cleo votes")
        changeVote("Ben")
        sheetAct("Abstain").performClick()
        noSheet()
        compose.sees("For 0")
        compose.sees("abstains")
    }

    @Test
    fun `a vote left as it was closes the sheet`() {
        show(motion { vote(Choice.For, 3) })
        changeVote("Ben")
        sheetAct("Cast").performClick()
        noSheet()
        compose.sees("For 3")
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
        compose.sees("Cleo votes")
    }

    @Test
    fun `a rider the seat already has closes the sheet`() {
        show(motion { rider(CLEO, Choice.For, bars = true) })
        compose.tapButton("Rider or prediction")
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
        compose.sees("Cleo votes")
        changeVote("Ben")
        compose.onNodeWithContentDescription("Close").performClick()
        noSheet()
        compose.sees("For 3")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet a cast vote is changed from the voting order`() {
        show(motion { vote(Choice.For, 3) })
        compose.onNodeWithText("Votes so far").assertDoesNotExist()
        compose.assertScreenRules()
        changeVote("Ben")
        compose.assertScreenRules()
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
        compose.assertScreenRules()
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
        compose.sees("Record For")
        compose.onNodeWithText("Votes").assertDoesNotExist()
        compose.assertScreenRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the table view of a tablet has no side pane, so its ballot has the votes`() {
        val app = Device().start(motion { vote(Choice.For, 3) }, Screen.Table)
        compose.setContent { Shell(app) }
        compose.sees("Votes so far")
        changeVote("Ben")
        sheet("Against").performClick()
        sheetAct("Cast").performClick()
        noSheet()
        compose.sees("3 Against")
    }

    @Test
    fun `an election asks for whom, and the ballot names who still votes`() {
        show(sixVoting(AgendaOutcome.ElectPlayer))
        compose.sees("Vote for whom?")
        compose.sees("Anna (speaker)")
        compose.assertScreenRules()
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
        compose.pinned("Record For").assertIsDisplayed()
        compose.sees("For wins, 3 to 0")
        compose.assertScreenRules()
        compose.onNodeWithText("Record Against").assertDoesNotExist()
        compose.tapButton("Another outcome")
        compose.assertScreenRules()
        compose.tapButton("Record Against")
        compose.sees("Test motion")
        compose.sees("Against wins")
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
        compose.tapButton("Another outcome")
        compose.sees("Record Against")
        systemBack()
        compose.onNodeWithText("Record Against").assertDoesNotExist()
        compose.pinned("Record For").assertIsDisplayed()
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
        compose.tapButton("Rider or prediction")
        compose.assertScreenRules()
        sheet("Cleo").performClick()
        sheet("Against").performClick()
        sheet("Imperial Rider").performClick()
        sheetAct("Add").performClick()
        noSheet()
        compose.onNodeWithText("Cleo predicts Against", substring = true).performScrollTo().assertIsDisplayed()

        compose.tapButton("For")
        compose.tapButton("3")
        compose.pinned("Cast").performClick()
        compose.onNodeWithText("Rider or prediction").assertDoesNotExist()
    }

    @Test
    fun `a rider half entered is there again after a restart, and is gone once it is added`() {
        val app = Device().start(motion())
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Shell(app) }
        compose.tapButton("Rider or prediction")
        sheet("Cleo").performClick()
        sheet("Against").performClick()
        sheet("Imperial Rider").performClick()
        restoration.emulateSavedInstanceStateRestore()
        sheetAct("Add").assertIsEnabled().performClick()
        noSheet()
        val rider = app.session.state.value!!.game.agenda.open!!.riders.single()
        assertEquals(CLEO, rider.seat)
        assertEquals(Choice.Against, rider.prediction)
        assertNotNull(rider.source)
        tapBar("Undo")
        noSheet()
        compose.tapButton("Rider or prediction")
        sheetAct("Add").assertIsNotEnabled()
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
        compose.tapButton("Rider or prediction")
        sheet("Ben").performClick()
        sheet("For").performClick()
        sheetAct("Add").performClick()
        compose.sees("Cleo votes")
        compose.sees("Ben played a rider and cannot vote on this agenda.")
        compose.assertScreenRules()
        compose.tapButton("Ben votes anyway")
        compose.assertScreenRules()
        sheet("For").performClick()
        sheet("4").performClick()
        sheetAct("Cast").performClick()
        compose.onNodeWithText("Anyway").performClick()
        noSheet()
        compose.sees("For 4")
    }

    @Test
    fun `a Politics Rider is recorded by its name and moves the speaker`() {
        val app = Device().start(
            game(seats = 3) {
                agendaPhase()
                openAgenda("Test motion")
            },
        )
        compose.setContent { Shell(app) }
        compose.tapButton("Rider or prediction")
        sheet("Ben").performClick()
        sheet("For").performClick()
        sheet("Politics Rider").performClick()
        compose.assertScreenRules()
        sheetAct("Add").performClick()
        compose.sees("Cleo votes")
        compose.sees("Ben predicts For (Politics Rider)")
        compose.runOnIdle { app.session.perform { resolveAgenda(Choice.For) } }
        compose.runOnIdle { assertEquals(BEN, app.session.state.value?.game?.speaker()) }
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
        compose.tapButton("Rider or prediction")
        sheet("Ben").performClick()
        sheet("For").performClick()
        sheet("Prediction only").performClick()
        sheetAct("Add").performClick()
        compose.sees("Ben votes")
    }

    /** Ben has three votes and Anna one, by name, for the hidden card of Covert Legislation. */
    private fun covert(play: Script.() -> Unit = {}) = Device().start(
        game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            agendaPhase()
            openCard("covert")
            play()
        },
    )

    @Test
    fun `after the vote on a hidden card one question makes its outcome count`() {
        val app = covert {
            vote(Choice.Named("Ben"), 3, BEN)
            vote(Choice.Named("Anna"), 1, CLEO)
            abstain(ANNA)
        }
        compose.setContent { Shell(app) }
        compose.onAllNodesWithText("Which card was it?").onFirst().assertIsDisplayed()
        compose.assertScreenRules()
        compose.onNode(hasSetTextAction()).performTextInput("censure")
        compose.tap("Political Censure")
        compose.sees("Ben wins, 3 to 1")
        compose.assertScreenRules()
        compose.tapAsShown("Record Ben")
        compose.runOnIdle {
            val game = app.session.state.value!!.game
            assertEquals(1, game.points(BEN))
            assertEquals(Choice.Player(BEN), game.laws().single().elected)
        }
    }

    @Test
    fun `a hidden card that is not listed leaves the outcome alone`() {
        val app = covert { listOf(BEN, CLEO, ANNA).forEach { vote(Choice.Named("Ben"), 1, it) } }
        compose.setContent { Shell(app) }
        compose.tap("Card not listed")
        compose.tapAsShown("Record Ben")
        compose.runOnIdle {
            val game = app.session.state.value!!.game
            assertEquals(Choice.Named("Ben"), game.agendasThisRound().single().outcome)
            assertEquals(emptyList(), game.laws())
        }
    }

    @Test
    fun `a hidden vote counted at the table asks for the card as well`() {
        val app = covert()
        compose.setContent { Shell(app) }
        compose.tapButton("Counted at the table")
        sheet("Card not listed").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("censure")
        sheet("Political Censure").performClick()
        sheet("Record Ben").performClick()
        compose.runOnIdle { assertEquals(1, app.session.state.value!!.game.points(BEN)) }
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
        compose.sees("Ben's faction does not vote on agendas.")
        compose.tapButton("Ben votes anyway")
        val ballot = ShadowDialog.getLatestDialog()
        sheet("For").performClick()
        sheet("4").performClick()
        sheetAct("Cast").performClick()
        // In a window opened after the sheet's, so above it: in the screen's own it would be covered.
        compose.onNode(hasText("Anyway") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        assertNotSame(ballot, ShadowDialog.getLatestDialog())
        compose.assertScreenRules()
        // Held back: back and Cancel keep the vote as typed.
        back()
        compose.onNodeWithText("Anyway").assertDoesNotExist()
        sheetAct("Cast").performClick()
        compose.onNodeWithText("Cancel").performClick()
        sheetAct("Cast").assertIsEnabled().performClick()
        compose.onNodeWithText("Anyway").performClick()
        noSheet()
        compose.sees("For 4")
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
        compose.sees("Second agenda")
        compose.assertScreenRules()
        press("Vote again on Fleet Regulations")
        repeat(3) { compose.pinned("Abstain").performClick() }
        compose.tapButton("Record Against")
        compose.onNodeWithText("Vote again on Fleet Regulations").assertDoesNotExist()
        // Miscount was the second agenda of the two, and its second vote does not make a third.
        compose.sees("Agendas done")
        compose.assertScreenRules()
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
        compose.tapButton("2")
        compose.pinned("Cast").performClick()
        repeat(2) { compose.pinned("Abstain").performClick() }
        press("Record Lodor")
        compose.sees("Who controls Lodor?")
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
        compose.assertScreenRules()
        choices.forEach { compose.onNode(hasText(it) and isSelectable()).assertInReach() }
        (listOf("Clear", "Cast", "Abstain", "Rider or prediction") + (0..9).map { "$it" }).forEach {
            compose.pinned(it).assertInReach()
        }
        compose.onNodeWithContentDescription("Delete").assertInReach()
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
        compose.pinned("Ben votes anyway").assertInReach()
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
        compose.pinned("Cleo votes anyway").assertInReach()
        compose.pinned("Rider or prediction").assertInReach()
    }

    @Test
    fun `on a phone Cast and Abstain are in reach whoever is elected`() {
        show(sixVoting(AgendaOutcome.ElectPlayer))
        compose.pinned("Cast").assertInReach()
        compose.pinned("Abstain").assertInReach()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `on a phone on its side the number pad and Cast are in reach`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        compose.assertScreenRules()
        assertPadInReach()
        compose.pinned("Cast").assertInReach()
        compose.pinned("Abstain").assertInReach()
        compose.pinned("For").assertInReach()
        compose.pinned("Against").assertInReach()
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
        compose.pinned("3").performClick()
        press("Cast")
        compose.onNodeWithText("Cleo votes").assertWhole()
        compose.onNodeWithText("Ben 3").assertWhole()
    }

    private fun assertPadInReach() {
        (listOf("Clear") + (0..9).map { "$it" }).forEach { compose.pinned(it).assertInReach() }
        compose.onNodeWithContentDescription("Delete").assertInReach()
    }

    private fun sixVoting(kind: AgendaOutcome) = game(seats = 6) {
        agendaPhase()
        act { openAgenda("Test motion", AgendaType.Law, kind) }
    }

    @Test
    fun `Cast waits for a choice and a number`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        compose.pinned("Cast").assertIsNotEnabled()
        compose.tapButton("For")
        compose.pinned("Cast").assertIsNotEnabled()
        compose.tapButton("3")
        compose.pinned("Cast").assertIsEnabled()
    }

    @Test
    fun `a rider is added once it has a player and an outcome`() {
        show(sixVoting(AgendaOutcome.ForAgainst))
        compose.tapButton("Rider or prediction")
        sheetAct("Add").assertIsNotEnabled()
        sheet("Cleo").performClick()
        sheetAct("Add").assertIsNotEnabled()
        sheet("Against").performClick()
        sheetAct("Add").assertIsEnabled()
        compose.assertScreenRules()
    }

    @Test
    fun `back and the cross close the rider and stay on the ballot`() {
        show(motion())
        compose.tapButton("Rider or prediction")
        back()
        noSheet()
        compose.sees("Ben votes")
        compose.tapButton("Rider or prediction")
        compose.onNodeWithContentDescription("Close").performClick()
        noSheet()
        compose.sees("Rider or prediction")
    }

    @Test
    fun `the way to the next round makes room for the keyboard`() {
        show(game(seats = 3) { agendaPhase() })
        type("Card or name", "Minister")
        compose.runOnIdle { view.typeOnPhone() }
        compose.onNodeWithText("Start round 2").assertDoesNotExist()
        compose.runOnIdle { view.cover() }
        compose.sees("Start round 2")
    }

    @Test
    fun `on a phone the keyboard makes way for the votes once a name is tapped`() {
        nameTyped { view.typeOnPhone() }
        compose.tapButton("2")
        castForLodor()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does on a tablet`() {
        nameTyped { view.cover(top = 36, bottom = 48, keyboard = 552) }
        compose.pinned("2").assertInReach().performClick()
        castForLodor()
    }

    private fun nameTyped(raiseKeyboard: () -> Unit) {
        show(sixVoting(AgendaOutcome.ElectPlanet))
        type("Name", "Lod")
        compose.runOnIdle(raiseKeyboard)
        compose.onNodeWithText("Abstain").assertDoesNotExist()
        compose.onNodeWithText("Lod").assertIsDisplayed()
        compose.tapButton("Lodor")
    }

    private fun castForLodor() {
        compose.pinned("Cast").assertInReach().performClick()
        compose.sees("Lodor 2")
    }
}
