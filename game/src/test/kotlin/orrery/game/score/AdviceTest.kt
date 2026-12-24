package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.catalog.VpSourceId
import orrery.game.event.GameEvent
import orrery.game.event.PhaseEntered
import orrery.game.frontier.giveStyx
import orrery.game.log.GameState
import orrery.game.log.advise
import orrery.game.round.Phase
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.styx

private val STAGE_ONE = listOf("corner", "develop", "diversify", "monument", "expand_borders", "lead")
    .map(::ObjectiveId)
private val STAGE_TWO = ObjectiveId("conquer")
private object VpSourceIds {
    val CUSTODIANS = VpSourceId("custodians")
    val IMPERIAL = VpSourceId("imperial")
    val MUTINY = VpSourceId("mutiny")
}
private val SECRETS = listOf("fsn", "sar", "csl", "ctr").map(::ObjectiveId)

class AdviceTest {
    private fun codes(state: GameState, events: List<GameEvent>) = advise(state, events).map { it.code }

    /** The act draws exactly [expected] and still changes the game when done. */
    private fun Script.advised(vararg expected: String, command: GameState.() -> List<GameEvent>) {
        val events = state.command()
        assertEquals(expected.toList(), codes(state, events))
        advise(state, events).forEach { assertTrue(it.text.endsWith(".")) }
        val before = state
        act { events }
        assertTrue(state != before, "the act did nothing")
    }

    @Test
    fun `stage two before all of stage one`() {
        val play = game(seats = 3) { STAGE_ONE.take(4).forEach { reveal(it) } }
        play.advised("stage-order") { reveal(STAGE_TWO) }
    }

    @Test
    fun `a sixth card of one stage`() {
        val play = game(seats = 3) { STAGE_ONE.take(4).forEach { reveal(it) } }
        play.advised { reveal(STAGE_ONE[4]) }
        play.advised("too-many-stage") { reveal(STAGE_ONE[5]) }
    }

    @Test
    fun `a second public in one status phase`() {
        val play = game(seats = 3) {
            STAGE_ONE.take(3).forEach { reveal(it) }
            score(BEN, STAGE_ONE[0])
            act { listOf(PhaseEntered(Phase.Status)) }
        }
        play.advised { toggleScore(BEN, STAGE_ONE[1]) }
        play.advised { toggleScore(ANNA, STAGE_ONE[1]) }
        play.advised("public-limit") { toggleScore(BEN, STAGE_ONE[2]) }
        play.nextRound()
        play.act { listOf(PhaseEntered(Phase.Status)) }
        play.advised { toggleScore(ANNA, STAGE_ONE[0]) }
    }

    @Test
    fun `a second secret in one status phase`() {
        val play = game(seats = 3) { act { listOf(PhaseEntered(Phase.Status)) } }
        play.advised { toggleScore(BEN, SECRETS[0]) }
        play.advised("secret-limit") { toggleScore(BEN, SECRETS[1]) }
    }

    @Test
    fun `more secrets than the cap`() {
        val play = game(seats = 3)
        play.advised("secret-cap") { setSecretCount(BEN, 4) }
        SECRETS.take(3).forEach { play.score(BEN, it) }
        play.advised("secret-cap") { toggleScore(BEN, SECRETS[3]) }
    }

    @Test
    fun `a secret somebody else has`() {
        val play = game(seats = 3) { score(BEN, SECRETS[0]) }
        play.advised("secret-taken") { toggleScore(ANNA, SECRETS[0]) }
    }

    @Test
    fun `custodians twice`() {
        val play = game(seats = 3) { addPoints(BEN, "custodians") }
        play.advised("custodians-twice") { addPoints(ANNA, VpSourceIds.CUSTODIANS) }
    }

    @Test
    fun `a point beyond the target`() {
        val play = game(seats = 3) { points(BEN, 10) }
        play.advised("over-target") { addPoints(BEN, VpSourceIds.IMPERIAL) }
        play.advised { addPoints(BEN, VpSourceIds.MUTINY, -1) }
    }

    @Test
    fun `taking back an objective of an earlier round, and not one of this round`() {
        val play = game(seats = 3) {
            reveal(STAGE_ONE[0])
            score(BEN, STAGE_ONE[0])
        }
        assertEquals(emptyList(), play.advice { toggleScore(BEN, STAGE_ONE[0]) })
        play.everyonePasses()
        play.nextRound()
        assertEquals(listOf("old-score"), play.advice { toggleScore(BEN, STAGE_ONE[0]) })
        assertEquals(listOf("old-score"), play.advice { unreveal(STAGE_ONE[0]) })
        play.advised("old-score") { toggleScore(BEN, STAGE_ONE[0]) }
    }

    @Test
    fun `scoring after the end`() {
        val play = game(seats = 3) {
            reveal(STAGE_ONE[0])
            endGame(ANNA)
        }
        play.advised("game-over") { toggleScore(BEN, STAGE_ONE[0]) }
        play.advised("game-over") { setSecretCount(BEN, 2) }
        play.advised("game-over") { reveal(STAGE_ONE[1]) }
        assertEquals(emptyList(), codes(play.state, play.state.reopenGame()))
        assertEquals(emptyList(), codes(play.state, play.state.losePoint(play.state.ledger(BEN).single().id)))
    }

    @Test
    fun `a transfer gives no false advice`() {
        val play = game(seats = 3) {
            points(ANNA, 9)
            addPoints(ANNA, "sftt")
            act { listOf(PhaseEntered(Phase.Status)) }
        }
        val id = play.state.ledger(ANNA).last().id
        assertEquals(emptyList(), codes(play.state, play.state.transferPoint(id, CLEO)))
    }

    @Test
    fun `a second point of a source there is one of`() {
        val edge = BASE_GAME.copy(pok = true, thundersEdge = true)
        listOf("styx", "shard").forEach { source ->
            val play = game(seats = 3, ruleset = edge) { addPoints(BEN, source) }
            play.advised("point-held") { addPoints(ANNA, VpSourceId(source)) }
        }
    }

    @Test
    fun `moving such a point, or a second Support for the Throne, gives no advice`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(thundersEdge = true)) {
            styx(ANNA)
            addPoints(ANNA, "sftt")
        }
        play.advised { giveStyx(BEN) }
        play.advised { addPoints(BEN, VpSourceId("sftt")) }
    }
}
