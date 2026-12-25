package orrery.app.ui.now

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
import orrery.app.assertGrouped
import orrery.app.assertInReach
import orrery.app.assertScreenRules
import orrery.app.assertWhole
import orrery.app.ui.design.Brass
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryTheme
import orrery.app.ui.design.THEIR_TURN
import orrery.app.ui.design.Window
import orrery.catalog.StrategyCardId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.event.GameEvent
import orrery.game.event.NaaluTokenSet
import orrery.game.event.PhaseEntered
import orrery.game.event.SecondariesClosed
import orrery.game.event.SecondaryAnswered
import orrery.game.event.SpeakerSet
import orrery.game.event.StrategyCardPicked
import orrery.game.event.StrategyCardPlayed
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.followers
import orrery.game.score.VpSource
import orrery.game.score.ledger
import orrery.game.score.points
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.setup.nameOf
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.vote

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class NowScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val acts = mutableListOf<List<GameEvent>>()

    private fun show(play: Script, side: Boolean = true) =
        show({ play.state }, { acts += play.state.it() }, side = side)

    /** The screen alone. [state] is read as it is composed, so a change of what it reads shows. */
    private fun show(
        state: () -> GameState,
        onAct: (Command) -> Unit = {},
        onScore: () -> Unit = {},
        side: Boolean = true,
    ) = compose.setContent {
        OrreryTheme {
            Window {
                NowScreen(state(), onAct, agenda = { Text("agenda slot") }, onScore = onScore, side = side)
            }
        }
    }

    private fun menus(vararg names: String) = names.forEach {
        compose.onNodeWithContentDescription("More: $it").assertExists()
    }

    private fun noMenus() = compose.onAllNodes(hasContentDescription("More: ", substring = true)).assertCountEquals(0)

    @Test
    fun `the others' rows offer a battle in the action phase, not the row of the player on turn`() {
        val play = game(seats = 3)
        val attacked = mutableListOf<SeatId>()
        compose.setContent {
            OrreryTheme { Window { NowScreen(play.state, {}, agenda = {}, onAttack = { attacked += it }) } }
        }
        menus("Ben", "Cleo")
        compose.onNodeWithContentDescription("More: Anna").assertDoesNotExist()

        compose.onNodeWithContentDescription("More: Cleo").performScrollTo().performClick()
        compose.onNodeWithText("Start a battle").performClick()

        assertEquals(listOf(CLEO), attacked)
    }

    @Test
    fun `no row offers a battle outside the action phase`() {
        val play = game(seats = 3, startIn = Phase.Strategy)
        compose.setContent { OrreryTheme { Window { NowScreen(play.state, {}, agenda = {}, onAttack = {}) } } }

        noMenus()
    }

    @Test
    fun `no row offers a battle in a game that is only looked at`() {
        val play = game(seats = 3)
        compose.setContent {
            OrreryTheme {
                CompositionLocalProvider(LocalReadOnly provides true) {
                    Window { NowScreen(play.state, {}, agenda = {}, onAttack = {}) }
                }
            }
        }

        noMenus()
    }

    /** Anna has 1 and 8, Ben 2 and 3, Cleo 4 and 5. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 4, 8, 3, 5)
        startActionPhase()
        play()
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `a phone on its side says whose turn it is and has every button in reach`() = usableSideways()

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `so it does with the system bars taken off`() = usableSideways()

    private fun usableSideways() {
        val app = Device().start(dealt { endTurn() }, Screen.Now)
        compose.setContent { Shell(app) }
        // The headline comes first, then the seats in their order.
        compose.onAllNodesWithText("Ben").onFirst().assertWhole()
        compose.onNodeWithText("Next: Cleo").assertWhole()
        listOf("Play Diplomacy", "Play Politics", "Pass", "End turn", "Undo: Anna ended turn", "Redo").forEach {
            compose.onNodeWithText(it).assertInReach()
        }
        val ways = listOf(
            "Score" to Screen.Score,
            "Players" to Screen.Players,
            "Tools" to Screen.Tools,
            "Now" to Screen.Now,
        )
        for ((name, screen) in ways) {
            compose.onNode(hasText(name) and isSelectable()).assertInReach().performClick()
            assertEquals(screen, app.navigator.current)
        }
    }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun `on its side a phone still shows two of the seats`() {
        compose.setContent { Shell(Device().start(dealt { endTurn() }, Screen.Now)) }
        val rows = compose.onAllNodes(hasContentDescription(" has ", substring = true), useUnmergedTree = true)
        val shown = rows.fetchSemanticsNodes().count { it.boundsInRoot.height >= it.size.height * 0.98f }
        assertTrue(shown >= 2, "$shown seats in sight")
    }

    private val names = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn")

    private fun sixTurns() = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        points(BEN, 5)
    }

    /** The points of a seat stand on its row. */
    private fun place(name: String): DpRect =
        compose.onNode(hasContentDescription("$name has", substring = true), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

    private fun assertInTurnOrder() {
        assertEquals(1, names.map { place(it).right }.distinct().size)
        assertEquals(names, names.sortedBy { place(it).top })
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows all six in turn order beside the turn`() {
        compose.setContent { Shell(Device().start(sixTurns(), Screen.Now)) }
        assertInTurnOrder()
        assertTrue(compose.onNodeWithText("End turn").getUnclippedBoundsInRoot().right < place("Anna").left)
        compose.onNodeWithContentDescription("Anna's turn, then Ben").assertWhole()
        assertBareSide(names)
        compose.assertScreenRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `without a side pane the seats stand under the turn`() {
        show(sixTurns(), side = false)
        assertInTurnOrder()
        compose.onNodeWithText("End turn").assertIsDisplayed()
        assertTrue(place("Anna").left < compose.onNodeWithText("End turn").getUnclippedBoundsInRoot().right)
    }

    /** Beside the phase stands what tells how the game is, never the score screen with its corrections. */
    private fun assertBareSide(pointsOf: List<String> = emptyList()) {
        compose.onNodeWithText("Adjust by hand").assertDoesNotExist()
        compose.onNodeWithText("Reveal objective").assertDoesNotExist()
        compose.onAllNodes(hasContentDescription(" plus 1", substring = true)).assertCountEquals(0)
        pointsOf.forEach { compose.onNodeWithContentDescription("$it has", substring = true).assertExists() }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows the seats beside the picks`() {
        compose.setContent { Shell(Device().start(game(seats = 3, startIn = Phase.Strategy) { pick(1) }, Screen.Now)) }
        compose.onNodeWithText("Ben picks").assertIsDisplayed()
        assertBareSide(listOf("Anna", "Ben", "Cleo"))
        compose.assertScreenRules()
    }

    private val ownPart = "Ben: Give the speaker token to any player"

    private fun politicsPlayed() = dealt {
        endTurn()
        play(3)
    }

    private fun top(text: String) =
        compose.onNodeWithText(text, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot().top

    @Test
    fun `what the player of a card does stands under the answers on a phone`() {
        show(politicsPlayed())
        assertTrue(top(ownPart) > top("Who follows?"))
        assertTrue(top(ownPart) > top("Anna"))
        assertTrue(top("Others may:") < top("Who follows?"))
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `and on a tablet, where the answers are the act too`() {
        show(politicsPlayed())
        assertTrue(top(ownPart) > top("Who follows?"))
        // The seats are beside it as well, so by the answer and not by the name.
        val answer = compose.onNodeWithContentDescription("Anna: Done").getUnclippedBoundsInRoot()
        assertTrue(top(ownPart) > answer.bottom)
        assertTrue(top("Others may:") < top("Who follows?"))
        compose.onAllNodesWithText(ownPart, substring = true).assertCountEquals(1)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows the seats beside the secondaries`() {
        compose.setContent { Shell(Device().start(dealt { play(8) }, Screen.Now)) }
        assertBareSide(listOf("Anna", "Ben", "Cleo"))
        compose.assertScreenRules()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows the votes and the laws beside the agenda`() {
        val play = game(seats = 3) {
            agendaPhase()
            openCard("minister_war")
            resolve(Choice.Player(CLEO))
            openAgenda("Test motion")
            vote(Choice.For, 3)
        }
        compose.setContent { Shell(Device().start(play, Screen.Now)) }
        assertBareSide()
        listOf("Voting order", "3 For", "Laws in play", "Minister of War").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.assertScreenRules()
    }

    /** A game in [phase] with Minister of War in play, elected to Cleo. */
    private fun ruled(phase: Phase) = game(seats = 3) {
        agendaPhase()
        openCard("minister_war")
        resolve(Choice.Player(CLEO))
        act { listOf(PhaseEntered(phase)) }
    }

    private fun showRuled(phase: Phase) = compose.setContent { Shell(Device().start(ruled(phase), Screen.Now)) }

    @Test
    @Config(qualifiers = TABLET)
    fun `a tablet shows the laws under the seats in the action phase, only to read`() = lawsUnderSeats(Phase.Action)

    @Test
    @Config(qualifiers = TABLET)
    fun `so it does in the strategy phase`() = lawsUnderSeats(Phase.Strategy)

    private fun lawsUnderSeats(phase: Phase) {
        showRuled(phase)
        compose.onNodeWithText("Minister of War").assertIsDisplayed().assertHasNoClickAction()
        val law = compose.onNodeWithText("Minister of War").getUnclippedBoundsInRoot()
        assertTrue(
            law.top > compose.onNodeWithContentDescription("Cleo has", substring = true)
                .getUnclippedBoundsInRoot().bottom,
        )
        compose.assertScreenRules()
    }

    @Test
    fun `a phone keeps the laws off the turn`() {
        showRuled(Phase.Action)
        compose.onNodeWithText("Laws in play").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `the status steps stand alone beside the status phase`() {
        showRuled(Phase.Status)
        compose.onNodeWithText("Laws in play").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `eight long names can be told apart, and End turn is whole`() {
        compose.setContent { Shell(Device().start(crowded(), Screen.Now)) }
        repeat(8) { assertNeverCut("Bartholomew the ${it + 1}th") }
        compose.onNodeWithText("End turn").assertWhole()
    }

    /** Wherever [name] is written, all of it is. Only native graphics measures text as a device does. */
    private fun assertNeverCut(name: String) {
        val nodes = compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty(), "$name is not written")
        nodes.forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertFalse(results.single().run { isLineEllipsized(lineCount - 1) }, "$name is cut")
        }
    }

    @Test
    fun `a phone shows whose turn it is and every seat's points in turn order`() {
        val app = Device().start(sixTurns(), Screen.Now)
        compose.setContent { Shell(app) }
        assertInTurnOrder()
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ben has 5").performScrollTo().assertIsDisplayed()
        val theirs = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, THEIR_TURN)
        compose.onNode(hasText("Anna") and theirs).assertExists()
        compose.assertScreenRules()
        compose.onNodeWithContentDescription("Ben has 5").performClick()
        assertEquals(Screen.Players, app.navigator.current)
    }

    @Test
    fun `the last of eight is brought into view when its turn comes`() {
        val play = game(seats = 8)
        var state by mutableStateOf(play.state)
        show({ state })
        repeat(7) { play.endTurn() }
        compose.runOnIdle { state = play.state }
        compose.onNodeWithContentDescription("Hugo has 0", useUnmergedTree = true).assertIsDisplayed()
        play.endTurn()
        compose.runOnIdle { state = play.state }
        compose.onNodeWithContentDescription("Anna has 0", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
    }

    @Test
    fun `after its strategy card a seat is told to end the turn`() {
        show(
            dealt {
                play(1)
                everyonesDone()
            },
        )
        compose.onNodeWithText("Leadership is resolved. End the turn.").assertIsDisplayed()
        compose.onNodeWithText("Play Imperial").assertDoesNotExist()
    }

    @Test
    fun `with everyone passed the status phase is next`() {
        show(game(seats = 3) { listOf(ANNA, BEN, CLEO).forEach { seat -> act { setPassed(seat, true) } } })
        compose.onNodeWithText("Everyone has passed").assertIsDisplayed()
        compose.assertScreenRules()
        compose.onNodeWithText("Status phase").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Status))), acts)
    }

    @Test
    fun `passing with an unplayed card waits for an anyway`() {
        val app = Device().start(dealt(), Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Pass").performClick()
        compose.onNodeWithText("Leadership is still unplayed.").assertIsDisplayed()
        compose.onNodeWithText("Next: Ben").assertIsDisplayed()
        compose.onNodeWithText("Anyway").performClick()
        compose.onNodeWithText("Next: Cleo").assertIsDisplayed()
    }

    @Test
    fun `a strategy card is played and answered`() {
        show(dealt())
        compose.onNodeWithText("Play Imperial").performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(StrategyCardPlayed(ANNA, StrategyCardId("imperial")))), acts)
    }

    @Test
    fun `each follower says done or skip, or everyone is done at once`() {
        show(dealt { play(8) })
        compose.onNodeWithText("Anna plays 8 Imperial").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ben: Done").performClick()
        compose.onNodeWithContentDescription("Cleo: Skip").performClick()
        compose.onNodeWithText("Everyone's done").performClick()
        assertEquals(
            listOf<List<GameEvent>>(
                listOf(SecondaryAnswered(BEN, true)),
                listOf(SecondaryAnswered(CLEO, false)),
                listOf(SecondariesClosed),
            ),
            acts,
        )
    }

    /** Like [show], but what is tapped happens. */
    private fun live(play: Script) {
        var state by mutableStateOf(play.state)
        val onAct: (Command) -> Unit = {
            play.act(it)
            state = play.state
        }
        show({ state }, onAct)
    }

    /** Where each follower's row and two answers are. */
    private fun followerBounds(vararg names: String): List<DpRect> = names.flatMap { name ->
        listOf(
            compose.onNodeWithText(name, useUnmergedTree = true),
            compose.onNodeWithContentDescription("$name: Done"),
            compose.onNodeWithContentDescription("$name: Skip"),
        ).map { it.getUnclippedBoundsInRoot() }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an answer is changed in its row, which stays as it was`() {
        val play = dealt { play(8) }
        live(play)
        val before = followerBounds("Ben", "Cleo")
        compose.onNodeWithContentDescription("Ben: Done").performClick()
        compose.onNodeWithContentDescription("Ben: Done").assertIsSelected()
        compose.onNodeWithContentDescription("Ben: Skip").assertIsNotSelected().performClick()
        compose.onNodeWithContentDescription("Ben: Skip").assertIsSelected()
        compose.onNodeWithContentDescription("Ben: Done").assertIsNotSelected()
        compose.onNodeWithContentDescription("Cleo: Done").assertIsNotSelected()
        assertEquals(before, followerBounds("Ben", "Cleo"))
        compose.assertScreenRules()
    }

    @Test
    fun `with the speaker named, everyone's done is the next thing`() {
        live(
            dealt {
                endTurn()
                play(3)
                follow(CLEO)
            },
        )
        compose.onAllNodesWithText("Cleo").filterToOne(hasClickAction()).performClick()
        compose.onNodeWithText("New speaker").assertDoesNotExist()
        compose.onNodeWithText("First: who is the new speaker?").assertDoesNotExist()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(Brass), useUnmergedTree = true).assertCountEquals(1)
        compose.assertGrouped()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `eight long names can be told apart among the followers, the passed ones said so`() {
        val play = crowded { play(5) }
        live(play)
        val followers = play.state.followers().map(play.state::nameOf)
        assertEquals(7, followers.size)
        followers.forEach(::assertNeverCut)
        val passed = play.state.followers().count { it in play.state.round.passed }
        compose.onAllNodesWithText("Passed", useUnmergedTree = true).assertCountEquals(passed)
        val first = followers.first()
        val before = followerBounds(first, followers[1])
        compose.onNodeWithContentDescription("$first: Skip").performClick()
        assertEquals(before, followerBounds(first, followers[1]))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a name too long to stand beside the answers has them on a line of their own`() {
        val seats = defaultSeats(3).map { it.copy(name = "Maximiliana Featherstonehaugh of House ${it.id.index + 1}") }
        val play = Script(createGame(seats, BASE_GAME)).apply {
            pick(1, 2, 4, 8, 3, 5)
            startActionPhase()
            play(1)
        }
        live(play)
        val name = seats[1].name
        assertNeverCut(name)
        val written = compose.onNodeWithText(name, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val done = compose.onNodeWithContentDescription("$name: Done")
        assertTrue(done.getUnclippedBoundsInRoot().top >= written.bottom)
        val before = done.getUnclippedBoundsInRoot()
        done.performClick()
        assertEquals(before, done.getUnclippedBoundsInRoot())
    }

    @Test
    fun `after Imperial the holder is one row from the objectives`() = scoresObjectives()

    @Test
    @Config(qualifiers = TABLET)
    fun `so they are on a tablet`() = scoresObjectives()

    private fun scoresObjectives() {
        var opened = 0
        val play = dealt { play(8) }
        show({ play.state }, onScore = { opened++ })
        compose.assertScreenRules()
        compose.onNodeWithText("Score objectives").assertIsDisplayed().performClick()
        assertEquals(1, opened)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the point for Mecatol Rex is given while Imperial is followed, and once`() {
        val play = dealt { play(8) }
        live(play)
        val before = followerBounds("Ben", "Cleo")
        compose.onNodeWithText("+1 Imperial").performClick()
        assertEquals(1, play.state.points(ANNA))
        assertEquals(VpSource.Imperial, play.state.ledger(ANNA).single().source)
        compose.onNodeWithText("+1 Imperial").assertHasNoClickAction()
        assertEquals(before, followerBounds("Ben", "Cleo"))
    }

    @Test
    fun `no other card offers a point`() {
        show(dealt { play(1) })
        compose.onNodeWithText("+1 Imperial").assertDoesNotExist()
    }

    @Test
    fun `Politics asks for the speaker`() {
        show(
            dealt {
                endTurn()
                play(3)
            },
        )
        compose.onNodeWithText("New speaker").assertIsDisplayed()
        compose.onNodeWithText("First: who is the new speaker?").assertIsDisplayed()
        // Quiet while something else comes first.
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(Brass), useUnmergedTree = true).assertCountEquals(0)
        compose.assertGrouped()
        // Anna is the speaker, so she is not offered; the tile of the follower shows the same name.
        compose.onAllNodesWithText("Cleo").filterToOne(hasClickAction()).performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(SpeakerSet(CLEO))), acts)
    }

    @Test
    fun `the 0 token is given to a seat`() {
        show(game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 4, 8, 3, 5) })
        compose.onNodeWithText("0 token: nobody").performScrollTo().performClick()
        compose.onAllNodesWithText("Cleo").filterToOne(hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(NaaluTokenSet(CLEO))), acts)
    }

    @Test
    fun `a 0 token given by mistake is put back`() {
        show(
            game(seats = 3, startIn = Phase.Strategy) {
                pick(1, 2, 4, 8, 3, 5)
                act { listOf(NaaluTokenSet(CLEO)) }
            },
        )
        compose.onNodeWithText("0 token: Cleo").performScrollTo().performClick()
        compose.onNodeWithText("Put it back").performScrollTo().performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(NaaluTokenSet(null))), acts)
    }

    @Test
    fun `the last pass leads to the status phase`() {
        show(game(seats = 3) { repeat(3) { pass() } })
        compose.onNodeWithText("1 · Score objectives").assertIsDisplayed()
    }

    @Test
    fun `the agenda phase shows the agenda panel`() {
        show(game(seats = 3) { act { listOf(PhaseEntered(Phase.Agenda)) } })
        compose.onNodeWithText("agenda slot").assertIsDisplayed()
    }

    @Test
    fun `under Checks and Balances a pick asks for whom it is`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            openCard("checks")
            resolve(Choice.For)
        }
        show(play)
        compose.onNodeWithText("Checks and Balances: Anna picks for another").assertIsDisplayed()
        compose.onNodeWithContentDescription("1 Leadership").performClick()
        assertEquals(emptyList(), acts)
        compose.onNodeWithText("Leadership for whom?").assertIsDisplayed()
        val inSheet = hasAnyAncestor(isDialog())
        compose.onNode(hasContentDescription("Anna") and inSheet).assertDoesNotExist()
        compose.onNode(hasContentDescription("Cleo") and inSheet).performClick()
        val leadership = play.state.setup.ruleset.strategyCards().first().id
        assertEquals(listOf<List<GameEvent>>(listOf(StrategyCardPicked(CLEO, leadership, by = ANNA))), acts)
        compose.onNodeWithText("Leadership for whom?").assertDoesNotExist()
    }

    @Test
    fun `the action phase can start with picks to come, at the end of the screen`() {
        show(game(seats = 3, startIn = Phase.Strategy) { pick(1) })
        compose.onNodeWithText("Ben picks a strategy card").assertIsDisplayed()
        compose.onNodeWithContentDescription("1 Leadership, taken by Anna").assertIsNotEnabled()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(Brass), useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Start action phase").performScrollTo().performClick()
        assertEquals(listOf<List<GameEvent>>(listOf(PhaseEntered(Phase.Action))), acts)
    }

    @Test
    fun `a game that is over leads on to its summary`() {
        val app = Device().start(game(seats = 3) { endGame(BEN) }, Screen.Now)
        compose.setContent { Shell(app) }
        compose.assertScreenRules()
        compose.onNodeWithText("Game summary").assertInReach().performClick()
        assertEquals(Screen.Timeline, app.navigator.current)
    }

    @Test
    fun `a winner the score no longer bears out can be taken back where the win is shown`() {
        val play = game(seats = 3) {
            points(BEN, 10)
            endGame(BEN)
            points(BEN, -1)
        }
        val app = Device().start(play, Screen.Now)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Ben has won").assertIsDisplayed()
        compose.onNodeWithText("The score has changed: Ben has 9").assertIsDisplayed()
        compose.onNodeWithText("Reopen game").performClick()
        compose.onNodeWithText("Ben has won").assertDoesNotExist()
    }

    @Test
    fun `a game that is over names its winner and offers nothing, whatever the phase`() {
        var phase by mutableStateOf(Phase.Strategy)
        show({
            game(seats = 3, startIn = Phase.Strategy) {
                if (phase != Phase.Strategy) act { listOf(PhaseEntered(phase)) }
                points(BEN, 10)
                endGame(BEN)
            }.state
        })
        Phase.entries.forEach {
            phase = it
            compose.onNodeWithText("Ben has won").assertIsDisplayed()
            compose.onAllNodes(hasClickAction()).assertCountEquals(0)
            compose.onNodeWithText("agenda slot").assertDoesNotExist()
        }
    }
}
