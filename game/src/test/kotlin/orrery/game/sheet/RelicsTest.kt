package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.RelicId
import orrery.testkit.ANNA
import orrery.testkit.BEN

private val SHARD = RelicId("shard")

class RelicsTest {
    @Test
    fun `a relic has one holder, and undoes`() {
        val play = factionGame()
        play.act { gainRelic(ANNA, SHARD) }
        play.act { gainRelic(BEN, SHARD) }

        assertEquals(emptyList(), play.state.relicsOf(ANNA))
        assertEquals(BEN, play.state.relicHolder(SHARD))
        play.undo()
        assertEquals(ANNA, play.state.relicHolder(SHARD))
    }

    @Test
    fun `gaining one held or losing one not held leaves no act`() {
        val play = factionGame()
        play.act { loseRelic(ANNA, SHARD) }
        play.act { gainRelic(ANNA, SHARD) }
        play.act { gainRelic(ANNA, SHARD) }

        assertEquals(2, play.log.liveActs.size)
    }

    @Test
    fun `the base game has no relics to add`() {
        assertEquals(emptyList(), factionGame(pok = false).state.relicsFor(ANNA))
    }
}
