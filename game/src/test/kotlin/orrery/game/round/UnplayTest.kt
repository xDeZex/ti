package orrery.game.round

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.StrategyCardId
import orrery.game.clock.TimerRules
import orrery.game.clock.countdown
import orrery.game.event.TimerSet
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game

class UnplayTest {
    private val leadership = StrategyCardId("leadership")
    private val diplomacy = StrategyCardId("diplomacy")

    /** Six seats, speaker Anna: seat n holds card n + 1. */
    private fun dealt(play: Script.() -> Unit = {}) = game(seats = 6, startIn = Phase.Strategy) {
        pick(1, 2, 3, 4, 5, 6)
        startActionPhase()
        play()
    }

    @Test
    fun `a card tapped by mistake is unused again turns later and the turn stays`() {
        val play = dealt {
            play(1)
            endTurn()
            endTurn()
        }
        val active = play.state.activeSeat()

        play.act { unplay(leadership) }

        assertEquals(emptySet(), play.state.round.played)
        assertEquals(listOf(leadership), play.state.unplayedCards(ANNA).map { it.id })
        assertEquals(active, play.state.activeSeat())
    }

    @Test
    fun `in the turn it was played the secondaries close and the card can be played again`() {
        val play = dealt { play(1) }

        play.act { unplay(leadership) }

        assertEquals(null, play.state.round.strategicAction)
        assertEquals(listOf(leadership), play.state.playableCards(ANNA).map { it.id })
    }

    @Test
    fun `another seat's card leaves the open secondaries and the turn's action`() {
        val play = dealt {
            play(1)
            act { closeSecondaries() }
            endTurn()
            play(2)
        }

        play.act { unplay(leadership) }

        assertEquals(diplomacy, play.state.round.strategicAction?.card)
        assertTrue(play.state.playableCards(BEN).isEmpty())
    }

    /** Nobody passes before their strategic action, so without it the pass cannot stand. */
    @Test
    fun `a seat that had passed is back in and the turn stays`() {
        val play = dealt {
            play(1)
            act { closeSecondaries() }
            pass()
        }
        val active = play.state.activeSeat()

        play.act { unplay(leadership) }

        assertEquals(emptySet(), play.state.round.passed)
        assertEquals(active, play.state.activeSeat())
        play.undo()
        assertEquals(setOf(ANNA), play.state.round.passed)
        assertEquals(setOf(leadership), play.state.round.played)
    }

    @Test
    fun `nothing for a card that is not used`() {
        assertEquals(emptyList(), dealt().state.unplay(leadership))
    }

    @Test
    fun `the secondaries of a later card have their whole time`() {
        val play = dealt {
            act { listOf(TimerSet(TimerRules.Default.copy(choice = 60_000))) }
            play(1)
        }
        play.now += 40_000
        play.act { unplay(leadership) }
        play.act { endTurn() }

        play.play(2)

        val last = play.log.records.last().at
        assertEquals(60_000, play.state.countdown(last)?.allowance)
    }
}
