package orrery.app.ui.now

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.AgendaId
import orrery.catalog.FactionId
import orrery.catalog.ObjectiveId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.event.LawEnacted
import orrery.game.event.PhaseEntered
import orrery.game.log.setEliminated
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.setup.renameSeat
import orrery.game.setup.setFaction
import orrery.store.Theme
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.Script
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.tech

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("now-phone", turns)

    @Test
    @Config(qualifiers = PHONE)
    fun dayPhone() = shoot("now-day-phone", turns, Theme.Day)

    @Test
    @Config(qualifiers = PHONE)
    fun playedPhone() = shoot("now-played-phone", played)

    @Test
    @Config(qualifiers = PHONE)
    fun passedPhone() = shoot("now-passed-phone", allPassed)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("now-tablet", turns)

    @Test
    @Config(qualifiers = TABLET)
    fun sixTablet() = shoot("now-six-tablet", six)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun sidewaysPhone() = shoot("now-sideways-phone", turns)

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS)
    fun crowdedSidewaysPhone() = shoot("now-crowded-sideways-phone", crowded())

    @Test
    @Config(qualifiers = PHONE)
    fun eliminatedPhone() = shoot("now-eliminated-phone", withoutOne())

    @Test
    @Config(qualifiers = TABLET)
    fun eliminatedTablet() = shoot("now-eliminated-tablet", withoutOne())

    private fun withoutOne() = game(seats = 4) { act { setEliminated(BEN, true) } }

    @Test
    @Config(qualifiers = PHONE)
    fun strategyPhone() = shoot("strategy-phone", picking)

    @Test
    @Config(qualifiers = TABLET)
    fun strategyTablet() = shoot("strategy-tablet", picking)

    /** Under Checks and Balances a card is picked for somebody else. */
    @Test
    @Config(qualifiers = PHONE)
    fun strategyForWhomPhone() {
        val play = game(seats = 6, startIn = Phase.Strategy) {
            openCard("checks")
            resolve(Choice.For)
        }
        compose.setContent { Shell(Device().start(play, Screen.Now)) }
        compose.onNodeWithContentDescription("1 Leadership").performClick()
        compose.shoot("strategy-for-whom-phone", compose.onNode(isDialog()))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun turnOrderPhone() = shoot("turn-order-phone", picked)

    @Test
    @Config(qualifiers = TABLET)
    fun turnOrderTablet() = shoot("turn-order-tablet", picked)

    /** The second round of a game of six, two cards with trade goods on them. */
    private val picking = game(seats = 6, speaker = BEN, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        everyonePasses()
        nextRound()
        pick(7, 2)
    }

    private val picked = game(seats = 3, startIn = Phase.Strategy) { pick(8, 4, 2, 1, 5, 3) }

    @Test
    @Config(qualifiers = PHONE)
    fun secondariesPhone() = shoot("secondaries-phone", politics)

    @Test
    @Config(qualifiers = TABLET)
    fun secondariesTablet() = shoot("secondaries-tablet", politics)

    /** Four players with two cards each; one has passed. */
    private val turns = game(seats = 4, startIn = Phase.Strategy) {
        pick(1, 6, 3, 4, 8, 5, 7, 2)
        startActionPhase()
        play(1)
        everyonesDone()
        endTurn()
        pass()
        points(ANNA, 3)
        points(BEN, 5)
    }

    /** Anna's card is done, and her turn is not. */
    private val played = game(seats = 4, startIn = Phase.Strategy) {
        pick(1, 6, 3, 4, 8, 5, 7, 2)
        startActionPhase()
        play(1)
        everyonesDone()
    }

    /** By correction: the last one to pass by the button starts the status phase. */
    private val allPassed = game(seats = 4) {
        listOf(ANNA, BEN, CLEO, DAN).forEach { seat -> act { setPassed(seat, true) } }
    }

    private val six = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        play(1)
        everyonesDone()
        endTurn()
        endTurn()
    }

    private val politics = game(seats = 6, startIn = Phase.Strategy) {
        pick(3, 4, 5, 6, 7, 8)
        startActionPhase()
        play(3)
        follow(BEN)
        skip(CLEO)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun imperialPhone() = shoot("secondaries-imperial-phone", imperial)

    private val imperial = game(seats = 3, startIn = Phase.Strategy) {
        pick(1, 2, 4, 8, 3, 5)
        startActionPhase()
        play(8)
        follow(BEN)
    }

    /** Names that cannot stand beside the answers. */
    @Test
    @Config(qualifiers = PHONE)
    fun longNamesSecondariesPhone() = shoot("secondaries-long-names-phone", longNames)

    private val longNames: Script = run {
        val seats = defaultSeats(4).map { it.copy(name = "Maximiliana Featherstonehaugh of House ${it.id.index + 1}") }
        Script(createGame(seats, BASE_GAME)).apply {
            pick(1, 6, 3, 4, 8, 5, 7, 2)
            startActionPhase()
            play(1)
            follow(BEN)
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun statusPhone() = shoot("status-phone", status)

    @Test
    @Config(qualifiers = TABLET)
    fun statusTablet() = shoot("status-tablet", status)

    @Test
    @Config(qualifiers = PHONE)
    fun statusRevealPhone() = shoot("status-reveal-phone", scored)

    @Test
    @Config(qualifiers = PHONE)
    fun statusTablePhone() = shoot("status-table-phone", atTheTable)

    @Test
    @Config(qualifiers = PHONE)
    fun crowdedPhone() = shoot("now-crowded-phone", crowded())

    @Test
    @Config(qualifiers = TABLET)
    fun crowdedTablet() = shoot("now-crowded-tablet", crowded())

    @Test
    @Config(qualifiers = TABLET)
    fun lawsTablet() = shoot(
        "now-laws-tablet",
        crowded {
            agendaPhase()
            listOf("minister_war", "minister_policy", "shard_of_the_throne").forEachIndexed { seat, card ->
                openCard(card)
                resolve(Choice.Player(SeatId(seat)))
            }
            listOf("regulations", "conventions").forEach { card ->
                openCard(card)
                resolve(Choice.For)
            }
            act { listOf(PhaseEntered(Phase.Action)) }
        },
    )

    @Test
    @Config(qualifiers = PHONE)
    fun crowdedSecondariesPhone() = shoot("secondaries-crowded-phone", crowded { play(5) })

    /** Every step is still to do, and two objectives lie open to score. */
    private val status = statusWith()

    private val scored = statusWith(StatusStep.ScoreObjectives)

    /** Two of the steps at the table are ticked off. */
    private val atTheTable = statusWith(
        StatusStep.ScoreObjectives,
        StatusStep.RevealObjective,
        StatusStep.DrawActionCards,
        StatusStep.RepairUnits,
    )

    /** The most there is to say: eight long names, each with an exception at a step or two. */
    private val exceptions = game(seats = 8, ruleset = BASE_GAME.copy(pok = true)) {
        val factions = listOf("yssaril", "sol", "arborec", "jolnar", "hacan", "letnev", "saar", "muaat")
        state.setup.seats.forEach { seat ->
            act { renameSeat(seat.id, "Maximiliane ${seat.id.index + 1}") }
            act { setFaction(seat.id, FactionId(factions[seat.id.index])) }
            tech(seat.id, "nm")
            tech(seat.id, "hm")
        }
        everyonePasses()
        act { finishStep(StatusStep.ScoreObjectives) }
        act { finishStep(StatusStep.RevealObjective) }
        listOf(
            "minister_policy" to Choice.Player(ANNA),
            "sanctions" to Choice.For,
            "regulations" to Choice.For,
        ).forEachIndexed { index, (card, elected) ->
            val law = state.setup.ruleset.agenda(AgendaId(card))!!
            act { listOf(LawEnacted(LawId(index + 1), law.name, elected, law.id)) }
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun statusExceptionsPhone() = shoot("status-exceptions-phone", exceptions)

    @Test
    @Config(qualifiers = TABLET)
    fun statusExceptionsTablet() = shoot("status-exceptions-tablet", exceptions)

    @Test
    @Config(qualifiers = PHONE)
    fun statusStartPhone() = shoot(
        "status-start-phone",
        game(seats = 6) {
            act { setFaction(BEN, FactionId("arborec")) }
            everyonePasses()
        },
    )

    private fun statusWith(vararg done: StatusStep) = game(seats = 6, startIn = Phase.Strategy) {
        reveal(ObjectiveId("diversify"))
        reveal(ObjectiveId("monument"))
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        everyonePasses()
        done.forEach { step -> act { finishStep(step) } }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun overPhone() = shoot("over-phone", over)

    @Test
    @Config(qualifiers = TABLET)
    fun overTablet() = shoot("over-tablet", over)

    private val over = game(seats = 6) {
        points(BEN, 10)
        endGame(BEN)
    }

    private fun shoot(name: String, play: Script, theme: Theme? = null) {
        val app = Device().start(play, Screen.Now)
        theme?.let(app::chooseTheme)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }
}

/** Eight seats with long names, the active one's among them. */
internal fun crowded(play: Script.() -> Unit = {}): Script {
    val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
    return Script(createGame(seats, BASE_GAME)).apply {
        pick(5, 6, 7, 8, 1, 2, 3, 4)
        startActionPhase()
        repeat(4) { pass() }
        play()
    }
}
