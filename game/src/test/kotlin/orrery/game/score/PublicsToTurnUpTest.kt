package orrery.game.score

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.GalacticEventId
import orrery.catalog.ObjectiveId
import orrery.game.agenda.Choice
import orrery.game.round.Phase
import orrery.testkit.BASE_GAME
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve

private val CARDS = listOf("diversify", "monument", "corner", "sway").map(::ObjectiveId)

/** How many public objectives lie face up on the table and are not in the app yet. */
class PublicsToTurnUpTest {
    private fun missing(play: Script) = play.state.publicsToTurnUp()

    @Test
    fun `two lie face up from setup`() {
        assertEquals(2, missing(game(seats = 3, startIn = Phase.Strategy)))
        assertEquals(1, missing(game(seats = 3, startIn = Phase.Strategy) { reveal(CARDS[0]) }))
        assertEquals(0, missing(game(seats = 3) { CARDS.take(2).forEach { reveal(it) } }))
        assertEquals(0, missing(game(seats = 3) { CARDS.take(3).forEach { reveal(it) } }))
    }

    @Test
    fun `each round's status phase has turned up one more`() {
        val play = game(seats = 3) {
            CARDS.take(2).forEach { reveal(it) }
            everyonePasses()
            nextRound()
        }
        assertEquals(1, missing(play))
    }

    @Test
    fun `an agenda that adds a card adds to what is due`() {
        val play = game(seats = 3) {
            CARDS.take(2).forEach { reveal(it) }
            openCard("incentive")
            resolve(Choice.For)
        }
        assertEquals(1, missing(play))
    }

    @Test
    fun `under Civilized Society the whole deck lies face up from setup`() {
        val civilized = BASE_GAME.copy(
            thundersEdge = true,
            galacticEvents = setOf(GalacticEventId("civilized_society")),
        )
        assertEquals(10, missing(game(seats = 3, ruleset = civilized)))
    }
}
