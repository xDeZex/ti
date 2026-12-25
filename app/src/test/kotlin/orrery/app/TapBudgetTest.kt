package orrery.app

import android.content.res.Resources
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.Vote
import orrery.game.clock.TimerRules
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.activeSeat
import orrery.game.round.stepsToDo
import orrery.game.score.points
import orrery.game.score.secretObjectives
import orrery.game.score.unrevealed
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.ownedTechs
import orrery.game.sheet.techName
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.tech

/**
 * The tap budgets of docs/UX.md, on a phone and (below) a tablet: from a state, an outcome in so many taps. A
 * target that has to be scrolled to costs more than its tap, so every one must be whole on the screen as it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
open class TapBudgetTest {
    @get:Rule
    val compose = createComposeRule()

    private val device = Device()
    protected open val timer: TimerRules? = null
    private lateinit var app: AppState
    private var taps = 0
    private val tablet get() = Resources.getSystem().configuration.screenWidthDp >= 840

    private val game: GameState get() = checkNotNull(app.session.state.value).game

    private fun show(start: AppState) {
        app = start
        compose.setContent { Shell(app) }
    }

    protected fun show(play: Script, screen: Screen.InGame = Screen.Now) = show(device.start(play, screen, timer))

    private fun tap(target: SemanticsNodeInteraction) {
        target.assertWhole().performClick()
        taps++
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and !hasSetTextAction())

    private fun tap(text: String) = tap(button(text))

    private fun tapDescribed(description: String) =
        tap(compose.onNode(hasContentDescription(description) and hasClickAction()))

    /** What [moves] does takes exactly [budget] taps. */
    private fun inTaps(budget: Int, moves: () -> Unit) {
        taps = 0
        moves()
        compose.waitForIdle()
        assertEquals(budget, taps, "taps")
    }

    /** Six seats, a card each in seat order, Anna's turn. */
    private fun sixTurns(play: Script.() -> Unit = {}) = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        play()
    }

    @Test
    fun `ending a turn is one tap`() {
        show(sixTurns())
        inTaps(1) { tap("End turn") }
        assertEquals(BEN, game.activeSeat())
    }

    @Test
    fun `ending a turn is one tap in the standing table view`() {
        show(sixTurns(), Screen.Table)
        inTaps(1) { tap("End turn") }
        assertEquals(BEN, game.activeSeat())
    }

    @Test
    fun `ending a turn is one tap in the flat table view`() {
        show(sixTurns(), Screen.Table)
        compose.runOnIdle { app.chooseTable(TableLook(flat = true)) }
        inTaps(1) { tap("End turn") }
        assertEquals(BEN, game.activeSeat())
    }

    @Test
    fun `passing is one tap when no advice applies`() {
        // Anna played the card a turn ago: passing in the same turn would be advised against.
        show(
            sixTurns {
                play(1)
                everyonesDone()
                repeat(6) { endTurn() }
            },
        )
        inTaps(1) { tap("Pass") }
        assertEquals(setOf(ANNA), game.round.passed)
        assertEquals(BEN, game.activeSeat())
    }

    @Test
    fun `a strategy pick is one tap, whichever card`() {
        show(game(seats = 6, startIn = Phase.Strategy))
        val cards = game.setup.ruleset.strategyCards()
        cards.forEach {
            compose.onNodeWithContentDescription("${it.initiative} ${it.name}").assertWhole()
        }
        val last = cards.last()
        inTaps(1) { tapDescribed("${last.initiative} ${last.name}") }
        assertEquals(mapOf(last.id to ANNA), game.round.picks)
    }

    @Test
    fun `everyone's done with the secondaries is one tap`() {
        show(sixTurns { play(1) })
        inTaps(1) { tap("Everyone's done") }
        assertNull(game.round.strategicAction)
        assertEquals(ANNA, game.activeSeat())
    }

    /** The status phase of the first round: two public objectives face up, six seats. */
    private fun statusWithObjectives(): Script {
        val two = game(seats = 6).state.unrevealed().take(2)
        return game(seats = 6) {
            two.forEach { reveal(it.id) }
            everyonePasses()
        }
    }

    /** The first card face up, which the status budgets score. */
    private val faceUp get() = game.setup.ruleset.objectives().single { it.id == game.score.revealed.first() }

    /** The first rows of the secret sheet, one for each seat: the sheet lists them by stage, then name. */
    private fun secrets() = game.secretObjectives().sortedWith(compareBy({ it.stage }, { it.name })).map { it.name }

    private fun scorePublic(seat: Seat) = tapDescribed("${seat.name}: ${faceUp.name}")

    private fun scoreSecret(seat: Seat, secret: String) {
        tapDescribed("${seat.name}: secret objective")
        tap(secret)
    }

    /** With the [last] card face up, or else the first. */
    private fun scoresInOneTap(last: Boolean) {
        val open = game.score.revealed.map { id -> game.setup.ruleset.objectives().single { it.id == id } }
        val shown = if (last) open else open.take(1)
        val chips = shown.flatMap { objective -> game.setup.seats.map { "${it.name}: ${objective.name}" } }
        chips.forEach { compose.onNodeWithContentDescription(it).assertWhole() }
        inTaps(1) { tapDescribed(chips.last()) }
        assertEquals(shown.last().vp, game.points(game.setup.seats.last().id))
    }

    /** The standings are six full rows, so on a phone only the first card may be whole without scrolling. */
    @Test
    fun `scoring a public objective is one tap on the score screen`() {
        show(statusWithObjectives(), Screen.Score)
        scoresInOneTap(last = tablet)
    }

    /** The secrets stand above, so a later card may need a scroll first. */
    @Test
    fun `scoring a public objective is one tap from Now in the status phase`() {
        show(statusWithObjectives())
        scoresInOneTap(last = false)
    }

    @Test
    fun `one seat scores a public and a secret and closes scoring in four taps`() {
        show(statusWithObjectives())
        val anna = game.setup.seats.first()
        inTaps(4) {
            scorePublic(anna)
            scoreSecret(anna, secrets().first())
            tap("Scoring done")
        }
        assertEquals(faceUp.vp + 1, game.points(anna.id))
        assertTrue(StatusStep.ScoreObjectives !in game.stepsToDo())
    }

    @Test
    fun `six seats score a public and a secret and the table reaches the next phase in 22 taps`() {
        show(statusWithObjectives())
        val next = game.unrevealed().sortedWith(compareBy({ it.stage }, { it.name })).first()
        val secrets = secrets()
        inTaps(22) {
            game.setup.seats.forEachIndexed { index, seat ->
                scorePublic(seat)
                scoreSecret(seat, secrets[index])
            }
            tap("Scoring done")
            tap("Reveal objective")
            tap("${next.name} · stage ${next.stage}")
            tap("All done: Round 2")
        }
        assertEquals(Phase.Strategy, game.round.phase)
        assertEquals(2, game.round.number)
        game.setup.seats.forEach { assertEquals(faceUp.vp + 1, game.points(it.id), it.name) }
    }

    @Test
    fun `six seats score a public only and close scoring in seven taps`() {
        show(statusWithObjectives())
        inTaps(7) {
            game.setup.seats.forEach(::scorePublic)
            tap("Scoring done")
        }
        game.setup.seats.forEach { assertEquals(faceUp.vp, game.points(it.id), it.name) }
    }

    @Test
    fun `combat is one tap from Now on a tablet and two on a phone`() = fromNow("Combat", Screen.Combat)

    @Test
    fun `the rules are one tap from Now on a tablet and two on a phone`() = fromNow("Rules", Screen.Reference)

    @Test
    fun `a battle against another player, both sides set, is two taps from Now`() {
        show(sixTurns())
        inTaps(2) {
            tapDescribed("More: Ben")
            tap("Start a battle")
        }
        assertEquals(Screen.Combat, app.navigator.current)
    }

    /** On a phone the stage bar holds its acts in a menu. */
    private fun fromNow(act: String, screen: Screen.InGame) {
        show(sixTurns())
        inTaps(if (tablet) 1 else 2) {
            if (!tablet) tapDescribed("More")
            tap(act)
        }
        assertEquals(screen, app.navigator.current)
    }

    @Test
    fun `casting a vote is three taps`() {
        show(
            game(seats = 6) {
                agendaPhase()
                openAgenda()
            },
        )
        val voter = SeatId(1)
        inTaps(3) {
            tap(compose.onNode(hasText("For") and isSelectable()))
            tap("3")
            tap("Cast")
        }
        assertEquals(listOf(Vote(voter, Choice.For, 3)), checkNotNull(game.agenda.open).votes)
    }

    @Test
    fun `undo and redo are one tap each from every screen of a game`() {
        show(game(seats = 6, ruleset = BASE_GAME.copy(thundersEdge = true)) { endTurn() })
        val screens = listOf(
            Screen.Now,
            Screen.Score,
            Screen.Players,
            Screen.Tools,
            Screen.Seats,
            Screen.Combat,
            Screen.Reference,
            Screen.Laws,
            Screen.Timeline,
            Screen.Frontier,
            Screen.Devices,
            Screen.Table,
        )
        val looks = screens.map { it to TableLook() } + (Screen.Table to TableLook(flat = true))
        for ((screen, look) in looks) {
            compose.runOnIdle {
                app.chooseTable(look)
                app.navigator.switchTo(Screen.Now)
                if (screen != Screen.Now) app.navigator.open(screen)
            }
            val here = "on $screen, $look"
            inTaps(1) { tap("Undo: Anna ended turn") }
            assertEquals(ANNA, game.activeSeat(), here)
            inTaps(1) { tap("Redo: Anna ended turn") }
            assertEquals(BEN, game.activeSeat(), here)
            assertEquals(screen, app.navigator.current)
        }
    }

    @Test
    fun `any seat's technologies are two taps from Now`() {
        val tech = CATALOG.technologies.first { it.factionId == null && it.current }.id
        show(sixTurns { (0..5).forEach { tech(SeatId(it), tech.value) } })
        val name = game.techName(tech)
        for (seat in game.setup.seats) {
            assertEquals(listOf(tech), game.ownedTechs(seat.id).toList())
            compose.runOnIdle { app.navigator.switchTo(Screen.Now) }
            inTaps(2) {
                tap(compose.onNode(hasText("Players") and isSelectable()))
                // The strip of the turn timer names the active player too.
                val strip = hasContentDescription("${seat.name}: ", substring = true)
                tap(compose.onNode(hasText(seat.name) and hasClickAction() and !strip))
            }
            compose.onNodeWithContentDescription("${seat.name} has $name").assertIsDisplayed()
        }
    }

    @Test
    fun `a six-seat game is created with the defaults in under 20 taps`() {
        show(device.start())
        taps = 0
        tap("New game")
        tap("Start")
        assertTrue(taps < 20, "$taps taps")
        assertEquals(Screen.Now, app.navigator.current)
        assertEquals(6, game.setup.seats.size)
        assertEquals(10, game.setup.ruleset.config.vpTarget)
        assertEquals(Phase.Strategy, game.round.phase)
    }

    @Test
    fun `the first pick of a new game is three taps from Home`() {
        show(device.start())
        inTaps(3) {
            tap("New game")
            tap("Start")
            tapDescribed("1 Leadership")
        }
        assertEquals(1, game.round.picks.size)
    }

    @Test
    fun `the first pick with the same group is four taps from Home`() {
        val names = listOf("Ada", "Ben", "Cleo", "Dan")
        val group = defaultSeats(4).zip(names) { seat, name -> seat.copy(name = name) }
        device.start().startGame(createGame(group, BASE_GAME))
        show(device.start().apply { navigator.home() })
        inTaps(4) {
            tap("New game")
            tap(names.joinToString())
            tap("Start")
            tapDescribed("1 Leadership")
        }
        assertEquals(names, game.setup.seats.map { it.name })
        assertEquals(1, game.round.picks.size)
    }
}

/** The same budgets on a tablet. */
@Config(qualifiers = TABLET)
class TapBudgetTabletTest : TapBudgetTest()

/** And with a turn timer, whose strip takes some of the height. */
class TimedTapBudgetTest : TapBudgetTest() {
    override val timer = TimerRules.Default
}

@Config(qualifiers = TABLET)
class TimedTapBudgetTabletTest : TapBudgetTest() {
    override val timer = TimerRules.Default
}
