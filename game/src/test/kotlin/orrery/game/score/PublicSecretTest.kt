package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import orrery.catalog.ObjectiveId
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.agenda.removeLaw
import orrery.game.event.PhaseEntered
import orrery.game.log.PointsFrom
import orrery.game.log.SourcePoints
import orrery.game.log.advise
import orrery.game.log.gameSummary
import orrery.game.round.Phase
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve

private val SECRETS = listOf("fsn", "sar", "csl", "ctr").map(::ObjectiveId)
private val SPY = SECRETS[0]
private val PUBLICS = listOf("corner", "develop").map(::ObjectiveId)

/** Classified Document Leaks elects the secret of this name. */
private fun Script.leak(name: String = "Form a Spy Network") {
    openCard("classified")
    resolve(Choice.Named(name))
}

private fun Script.repeal() = act { removeLaw(laws().single().id) }

class PublicSecretTest {
    private fun Script.advice(seat: SeatId, objective: ObjectiveId) =
        advise(state, state.setup.ruleset, state.toggleScore(seat, objective)).map { it.code }

    @Test
    fun `the elected secret lies among the publics without being a card of the deck`() {
        val play = game(seats = 4) { score(BEN, SPY) }
        play.leak("form a spy network")
        assertEquals(listOf(SPY), play.state.revealedObjectives().map { it.id })
        assertEquals(emptyList(), play.state.score.revealed)
        assertFalse(play.state.secretObjectives().any { it.id == SPY })
        assertEquals(emptyList(), play.state.unreveal(SPY))
    }

    @Test
    fun `others may score it`() {
        val play = game(seats = 4) { score(BEN, SPY) }
        play.leak()
        assertEquals(emptyList(), play.advice(CLEO, SPY))
        play.score(CLEO, SPY)
        assertEquals(1, play.state.points(CLEO))
        assertEquals(emptyList(), play.state.scoredSecrets(CLEO))
    }

    @Test
    fun `it no longer counts against the cap`() {
        val play = game(seats = 4) { SECRETS.take(3).forEach { score(BEN, it) } }
        play.leak()
        assertEquals(SECRETS.subList(1, 3), play.state.scoredSecrets(BEN).map { it.id })
        assertEquals(2, play.state.secretCount(BEN))
        assertEquals(emptyList(), play.advice(BEN, SECRETS[3]))
    }

    @Test
    fun `in the status phase it falls under the public limit`() {
        val play = game(seats = 4) {
            PUBLICS.forEach { reveal(it) }
        }
        play.leak()
        play.act { listOf(PhaseEntered(Phase.Status)) }
        play.score(BEN, SPY)
        assertEquals(emptyList(), play.advice(BEN, SECRETS[1]))
        assertEquals(listOf("public-limit"), play.advice(BEN, PUBLICS[0]))
    }

    @Test
    fun `its points are public ones while the law is in play`() {
        val play = game(seats = 4) { score(BEN, SPY) }
        fun rows() = gameSummary(CATALOG, play.log).sources.getValue(BEN)
        play.leak()
        assertEquals(listOf(SourcePoints(PointsFrom.PublicObjectives, 1)), rows())
        play.repeal()
        assertEquals(listOf(SourcePoints(PointsFrom.SecretObjectives, 1)), rows())
    }

    @Test
    fun `a repealed law makes it secret again and leaves the points`() {
        val play = game(seats = 4)
        play.leak()
        play.score(CLEO, SPY)
        play.repeal()
        assertEquals(emptyList(), play.state.revealedObjectives())
        assertEquals(1, play.state.points(CLEO))
        assertEquals(listOf(SPY), play.state.scoredSecrets(CLEO).map { it.id })
    }
}
