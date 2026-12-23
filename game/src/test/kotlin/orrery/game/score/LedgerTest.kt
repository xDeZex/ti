package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.log.GameState
import orrery.game.log.summary
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game

private val CORNER = ObjectiveId("corner")
private val SPY = ObjectiveId("fsn")
private val SPARK = ObjectiveId("sar")
private val SFTT = VpSourceId("sftt")

class LedgerTest {
    private fun GameState.undoText(play: Script) = summary(this, play.log.undoable!!)

    @Test
    fun `a grant remembers when it was made`() {
        val play = game(seats = 3) {
            repeat(3) { pass() }
            nextRound()
            startActionPhase()
            points(BEN, 1)
        }
        val grant = play.state.ledger(BEN).single()
        assertEquals(2, grant.round)
        assertEquals(Phase.Action, grant.phase)
        assertEquals(play.log.undoable!!.at, grant.at)
    }

    @Test
    fun `a moved Support for the Throne changes two scores in one act and undoes as one`() {
        val play = game(seats = 3) { addPoints(ANNA, "sftt") }
        val held = play.state.ledger(ANNA).single()
        assertTrue(play.state.isMovable(held))
        val before = play.state
        val records = play.log.records.size

        play.transfer(held.id, BEN)
        assertEquals(records + 1, play.log.records.size)
        assertEquals(0, play.state.points(ANNA))
        assertEquals(1, play.state.points(BEN))
        assertEquals(VpSource.Named(SFTT), play.state.ledger(BEN).single().source)
        assertEquals("Anna −1 Support for the Throne, Ben +1 Support for the Throne", before.undoText(play))

        play.undo()
        assertEquals(1, play.state.points(ANNA))
        assertEquals(0, play.state.points(BEN))
    }

    @Test
    fun `a point is lost, and nothing moves to the holder or a stranger`() {
        val play = game(seats = 3) { addPoints(ANNA, "sftt") }
        val id = play.state.ledger(ANNA).single().id
        play.transfer(id, ANNA)
        play.transfer(id, SeatId(5))
        play.transfer(GrantId(9), BEN)
        play.lose(GrantId(9))
        assertEquals(2, play.log.records.size)
        play.lose(id)
        assertEquals(0, play.state.points(ANNA))
        assertEquals(
            "Anna −1 Support for the Throne",
            summary(
                game(seats = 3) {
                    addPoints(ANNA, "sftt")
                }.state,
                play.log.undoable!!,
            ),
        )
    }

    @Test
    fun `sources are worth what the catalog says, with a sign`() {
        val play = game(seats = 3) {
            addPoints(ANNA, "custodians")
            addPoints(ANNA, "imperial")
            addPoints(ANNA, "mutiny", -1)
            addPoints(ANNA, "public_objective")
            addPoints(ANNA, "classified")
            addPoints(ANNA, "nothing")
            points(ANNA, 1)
        }
        val ledger = play.state.ledger(ANNA)
        assertEquals(listOf(1, 1, -1, 1), ledger.map { it.points })
        assertEquals(
            listOf("Custodians", "Imperial", "Mutiny", "By hand"),
            ledger.map { play.state.sourceName(it.source) },
        )
        assertEquals(VpSource.Custodians, ledger[0].source)
        assertEquals(VpSource.Imperial, ledger[1].source)
        assertTrue(play.state.custodiansTaken())
        assertFalse(play.state.isMovable(ledger[0]))
        assertEquals("Gift", play.state.sourceName(VpSource.Manual("Gift")))
    }

    @Test
    fun `the sources to add are those that carry points`() {
        val ids = game().state.addableSources().map { it.id.value }
        assertTrue("sftt" in ids && "custodians" in ids && "imperial" in ids && "mutiny" in ids)
        assertTrue(ids.none { it in listOf("public_objective", "secret_objective", "classified", "incentive") })
    }

    @Test
    fun `secrets are a count that is never below those scored`() {
        val play = game(seats = 3)
        assertEquals(1, play.state.secretCount(BEN))
        play.secrets(BEN, 1)
        play.secrets(BEN, -1)
        assertEquals(1, play.log.records.size)
        play.secrets(BEN, 0)
        assertEquals(0, play.state.secretCount(BEN))
        assertEquals("Ben has 0 secrets", summary(game(seats = 3).state, play.log.undoable!!))
        play.score(BEN, SPY)
        play.score(BEN, SPARK)
        assertEquals(2, play.state.secretCount(BEN))
        assertEquals(listOf(SPY, SPARK), play.state.scoredSecrets(BEN).map { it.id })
        play.secrets(BEN, 1)
        assertEquals(2, play.state.secretCount(BEN))
        play.secrets(BEN, 3)
        assertEquals(3, play.state.secretCount(BEN))
        play.secrets(ANNA, 1 + 1)
        assertEquals("Anna has 2 secrets", summary(game(seats = 3).state, play.log.undoable!!))
        assertTrue(play.state.secretObjectives().any { it.id == SPY })
        assertTrue(play.state.secretObjectives().none { it.id == CORNER })
    }

    @Test
    fun `a removed objective takes its points with it, in one act`() {
        val play = game(seats = 3) {
            reveal(CORNER)
            score(BEN, CORNER)
            score(CLEO, CORNER)
        }
        val before = play.state
        play.unreveal(CORNER)
        assertEquals(emptyList(), play.state.revealedObjectives())
        assertEquals(emptyList(), play.state.score.grants)
        assertEquals(
            "Ben unscored Corner the Market, Cleo unscored Corner the Market, Removed Corner the Market",
            before.undoText(play),
        )
        play.unreveal(CORNER)
        play.undo()
        assertEquals(before, play.state)
    }

    @Test
    fun `named points are summed up by their source`() {
        val play = game(seats = 3) { addPoints(BEN, "imperial") }
        assertEquals("Ben +1 Imperial", summary(game(seats = 3).state, play.log.undoable!!))
    }
}
