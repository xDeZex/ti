package orrery.app

import kotlin.test.assertEquals
import org.junit.Test
import orrery.catalog.FactionId
import orrery.galaxy.Atlas
import orrery.galaxy.Boxes
import orrery.galaxy.Draft
import orrery.galaxy.DraftSettings
import orrery.galaxy.FactionPick
import orrery.galaxy.PositionPick
import orrery.galaxy.SlicePick
import orrery.galaxy.draft
import orrery.game.SeatId
import orrery.game.setup.defaultSeats
import orrery.testkit.CATALOG

class DraftedTableTest {
    private val names = listOf("Ada", "Ben", "Cleo", "Dan", "Eve", "")
    private val factions = listOf("keleres", "ghost", "crimson", "sol", "hacan", "winnu")

    /** Every player takes the faction and position that stand at their own number. */
    private fun finished(boxes: Boxes): Draft {
        var draft = checkNotNull(Atlas(CATALOG).draft(DraftSettings(1, boxes, names, poolSize = 99)))
        while (!draft.complete) {
            val player = checkNotNull(draft.turn)
            val hand = draft.hand(player)
            val pick = when {
                hand.faction == null -> FactionPick(factions[player], "xxcha".takeIf { player == 0 })
                hand.position == null -> PositionPick(6 - player)
                else -> SlicePick(player)
            }
            val next = draft.pick(pick)
            check(next != draft) { "$pick is not allowed" }
            draft = next
        }
        return draft
    }

    @Test
    fun `players sit by table position with their names, factions and colours from the draft`() {
        val table = finished(Boxes(pok = true, thundersEdge = true)).table(CATALOG)

        assertEquals(listOf("Player 6", "Eve", "Dan", "Cleo", "Ben", "Ada"), table.seats.map { it.name })
        assertEquals((0..5).map(::SeatId), table.seats.map { it.id })
        assertEquals(defaultSeats(6).map { it.color }.reversed(), table.seats.map { it.color })
        assertEquals(
            listOf("winnu", "hacan", "sol", "crimson", "ghost").map(::FactionId),
            table.seats.take(5).map {
                it.faction
            },
        )
        assertEquals(SeatId(0), table.speaker)
    }

    @Test
    fun `a borrowed home picks the matching variant`() {
        val faction = finished(Boxes(pok = true, thundersEdge = true)).table(CATALOG).seats.last().faction

        val variant = CATALOG.factions.single { it.id == faction }
        assertEquals("keleres", variant.variantOf?.value)
        assertEquals("xxcha", variant.excludesFaction?.value)
    }

    @Test
    fun `the boxes of the draft are the boxes of the game`() {
        val config = finished(Boxes(pok = true, thundersEdge = true)).table(CATALOG).config

        assertEquals(true, config.pok)
        assertEquals(true, config.thundersEdge)
        assertEquals(10, config.vpTarget)
    }
}
