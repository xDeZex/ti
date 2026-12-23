package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import orrery.catalog.GalacticEventId
import orrery.catalog.PlanetId
import orrery.game.event.ObjectiveRevealed
import orrery.game.log.advise
import orrery.game.round.Phase
import orrery.game.round.finishStatus
import orrery.game.round.finishStep
import orrery.game.round.stepsToDo
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.planetValues
import orrery.game.sheet.setPlanetExhausted
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private val CIVILIZED = BASE_GAME.copy(
    thundersEdge = true,
    galacticEvents = setOf(GalacticEventId("civilized_society")),
)

private fun civilized(play: Script.() -> Unit) = game(seats = 3, ruleset = CIVILIZED, play = play)

private fun Script.finishSteps() = state.stepsToDo().forEach { step -> act { finishStep(step) } }

/** The galactic event that opens every public objective and moves the end to the end of the status phase. */
class CivilizedSocietyTest {
    @Test
    fun `reaching the target ends the game only after the status phase`() {
        val play = civilized { points(BEN, 10) }
        assertNull(play.state.contender())
        play.everyonePasses()
        assertNull(play.state.contender())
        play.finishSteps()
        assertEquals(BEN, play.state.contender())
        play.endGame(BEN)
        assertNull(play.state.contender())
        assertEquals(BEN, play.state.score.winner)
    }

    @Test
    fun `leaving the status phase with steps open ends it too`() {
        val next = civilized {
            points(BEN, 10)
            everyonePasses()
            finishStatus()
        }
        assertEquals(Phase.Strategy, next.state.round.phase)
        assertEquals(BEN, next.state.contender())

        val agenda = civilized {
            points(BEN, 10)
            everyonePasses()
            act { finishStatus(Phase.Agenda) }
        }
        assertEquals(BEN, agenda.state.contender())
    }

    @Test
    fun `a table that plays on is asked after the next status phase`() {
        val play = civilized {
            points(BEN, 10)
            everyonePasses()
            finishStatus()
            startActionPhase()
        }
        assertNull(play.state.contender())
        play.everyonePasses()
        play.finishSteps()
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `a target reached in the agenda phase waits for the next status phase`() {
        val play = civilized {
            points(BEN, 9)
            everyonePasses()
            act { finishStatus(Phase.Agenda) }
            points(BEN, 1)
        }
        assertNull(play.state.contender())
        play.nextRound()
        assertNull(play.state.contender())
        play.startActionPhase()
        play.everyonePasses()
        play.finishSteps()
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `without a seat at the target the game goes on`() {
        val play = civilized {
            points(BEN, 9)
            everyonePasses()
            finishSteps()
        }
        assertNull(play.state.contender())
    }

    @Test
    fun `influence of all planets plus trade goods breaks a tie, not who came first`() {
        val play = civilized {
            points(ANNA, 10)
            points(BEN, 10)
            points(CLEO, 9)
            act { gainPlanet(BEN, PlanetId("bereg")) }
            act { setPlanetExhausted(BEN, PlanetId("bereg"), true) }
            act { adjustCounter(BEN, Counter.TradeGoods, 2) }
            act { adjustCounter(ANNA, Counter.TradeGoods, 2) }
            act { adjustCounter(CLEO, Counter.TradeGoods, 9) }
            everyonePasses()
            finishSteps()
        }
        assertEquals(listOf(LevelSeat(BEN, 3), LevelSeat(ANNA, 2)), play.state.levelAtEnd())
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `a space station is no planet, so its influence breaks no tie`() {
        val play = civilized {
            points(ANNA, 10)
            points(BEN, 10)
            act { gainPlanet(ANNA, PlanetId("revelation")) }
            act { gainPlanet(BEN, PlanetId("bereg")) }
            everyonePasses()
            finishSteps()
        }
        assertEquals(listOf(LevelSeat(BEN, 1), LevelSeat(ANNA, 0)), play.state.levelAtEnd())
        assertEquals(2, play.state.planetValues(ANNA).influence)
    }

    @Test
    fun `without the event a tie is no matter of the sheets`() {
        val play = game(seats = 3) {
            points(ANNA, 10)
            points(BEN, 10)
            act { adjustCounter(BEN, Counter.TradeGoods, 2) }
        }
        assertEquals(emptyList(), play.state.levelAtEnd())
        assertEquals(ANNA, play.state.contender())
    }

    @Test
    fun `the publics are laid out in any order and the last one ends nothing`() {
        val (first, second) = game(ruleset = CIVILIZED).state.unrevealed().partition { it.stage == 1 }
        val play = game(ruleset = CIVILIZED)
        (second.take(5) + first.take(5)).forEach { card ->
            val state = play.state
            assertEquals(emptyList(), advise(state, state.setup.ruleset, listOf(ObjectiveRevealed(card.id))))
            play.reveal(card.id)
        }
        assertEquals(10, play.state.score.revealed.size)
        assertFalse(play.state.deckSpent())
        assertNull(play.state.contender())
    }

    @Test
    fun `a correction after the status phase still counts`() {
        val play = civilized {
            points(BEN, 10)
            everyonePasses()
            finishStatus()
            points(BEN, -1)
        }
        assertNull(play.state.contender())
        play.points(BEN, 1)
        assertEquals(BEN, play.state.contender())
    }

    @Test
    fun `a card lost in the agenda phase was still there at the end of the status phase`() {
        val play = civilized {
            points(BEN, 9)
            addPoints(BEN, "sftt")
            everyonePasses()
            act { finishStatus(Phase.Agenda) }
            lose(state.ledger(BEN).last().id)
        }
        assertEquals(9, play.state.points(BEN))
        assertEquals(BEN, play.state.contender())
        play.nextRound()
        assertEquals(BEN, play.state.contender())
    }
}
