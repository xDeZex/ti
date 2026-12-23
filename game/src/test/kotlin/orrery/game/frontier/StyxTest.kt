package orrery.game.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.game.score.points
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.EDGE_GAME
import orrery.testkit.game
import orrery.testkit.loseStyx
import orrery.testkit.styx

class StyxTest {
    @Test
    fun `Styx is worth a point to whoever holds it, and the point moves with it`() {
        val play = game(seats = 3, ruleset = EDGE_GAME) { styx(ANNA) }
        assertEquals(ANNA, play.state.styxHolder())
        assertEquals(1, play.state.points(ANNA))

        play.styx(BEN)
        assertEquals(BEN, play.state.styxHolder())
        assertEquals(listOf(0, 1), listOf(ANNA, BEN).map(play.state::points))
        assertEquals(1, play.state.score.grants.size)
        assertEquals(emptyList(), play.state.giveStyx(BEN))

        play.undo()
        assertEquals(ANNA, play.state.styxHolder())
    }

    @Test
    fun `lost, it is nobody's and can be taken again`() {
        val play = game(seats = 3, ruleset = EDGE_GAME) {
            styx(ANNA)
            loseStyx()
        }
        assertNull(play.state.styxHolder())
        assertEquals(0, play.state.points(ANNA))
        assertEquals(emptyList(), play.state.loseStyx())
        play.styx(ANNA)
        assertEquals(1, play.state.points(ANNA))
    }

    @Test
    fun `a point given on the score screen counts as holding it`() {
        val play = game(seats = 3, ruleset = EDGE_GAME) { addPoints(BEN, "styx") }
        assertEquals(BEN, play.state.styxHolder())
    }

    @Test
    fun `without the box there is no Styx to give`() {
        assertEquals(emptyList(), game(seats = 3).state.giveStyx(ANNA))
    }
}
