package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import orrery.catalog.ObjectiveId
import orrery.game.agenda.Choice
import orrery.game.log.advise
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve

private val STAGE_ONE = listOf(
    "corner",
    "develop",
    "diversify",
    "monument",
    "expand_borders",
    "lead",
    "research_outposts",
)
    .map(::ObjectiveId)
private val STAGE_TWO = listOf("centralize_trade", "conquer", "brain_trust", "golden_age", "galvanize", "subdue")
    .map(::ObjectiveId)

/** The agenda that turns up one public objective on top of the ten: stage I for For, stage II for Against. */
private fun Script.incentive(outcome: Choice) {
    openCard("incentive")
    resolve(outcome)
}

class ExtraPublicsTest {
    private fun Script.advice(objective: ObjectiveId) =
        advise(state, state.setup.ruleset, state.reveal(objective)).map { it.code }

    @Test
    fun `an extra public leaves the deck with its ten cards`() {
        listOf(Choice.For to STAGE_ONE[5], Choice.Against to STAGE_TWO[5]).forEach { (outcome, extra) ->
            val play = game(seats = 4) {
                STAGE_ONE.take(3).forEach { reveal(it) }
                incentive(outcome)
                reveal(extra)
                STAGE_ONE.drop(3).take(2).forEach { reveal(it) }
                STAGE_TWO.take(4).forEach { reveal(it) }
            }
            assertFalse(play.state.deckSpent(), "$outcome: one stage II card is still face down")
            play.reveal(STAGE_TWO[4])
            assertTrue(play.state.deckSpent(), "$outcome: the last card is up")
        }
    }

    @Test
    fun `the extra stage I raises the limit of its stage by one`() {
        val play = game(seats = 4) {
            incentive(Choice.For)
            STAGE_ONE.take(5).forEach { reveal(it) }
        }
        assertEquals(emptyList(), play.advice(STAGE_ONE[5]))
        play.reveal(STAGE_ONE[5])
        assertEquals(listOf("too-many-stage"), play.advice(STAGE_ONE[6]))
    }

    @Test
    fun `the extra stage II may come early, the next one may not`() {
        val play = game(seats = 4) {
            STAGE_ONE.take(3).forEach { reveal(it) }
            incentive(Choice.Against)
        }
        assertEquals(emptyList(), play.advice(STAGE_TWO[0]))
        play.reveal(STAGE_TWO[0])
        assertEquals(listOf("stage-order"), play.advice(STAGE_TWO[1]))
        STAGE_ONE.drop(3).take(2).forEach { play.reveal(it) }
        STAGE_TWO.drop(1).take(4).forEach { play.reveal(it) }
        assertEquals(emptyList(), play.advice(STAGE_TWO[5]))
    }

    @Test
    fun `the extra stage I is not one of the five that stage II waits for`() {
        val play = game(seats = 4) {
            incentive(Choice.For)
            STAGE_ONE.take(5).forEach { reveal(it) }
        }
        assertEquals(listOf("stage-order"), play.advice(STAGE_TWO[0]))
        play.reveal(STAGE_ONE[5])
        assertEquals(emptyList(), play.advice(STAGE_TWO[0]))
    }
}
