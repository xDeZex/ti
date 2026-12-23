package orrery.galaxy

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.Box
import orrery.catalog.Catalog

class PullListTest {
    private val atlas = Atlas(Catalog.load())

    private fun pull(mapString: String) = atlas.parseMapString(mapString).pullList(atlas)

    @Test
    fun `tiles are grouped by box in release order and sorted by number`() {
        val list = pull("18 101 c41 79 46 100 9 92 59")

        assertEquals(
            listOf(
                BoxPull(Box.Base, listOf("09", "18", "46")),
                BoxPull(Box.ProphecyOfKings, listOf("59", "79")),
                BoxPull(Box.ThundersEdge, listOf("92", "100", "101")),
                BoxPull(Box.Codex4, listOf("c41")),
            ),
            list.boxes,
        )
        assertEquals(9, list.count)
    }

    @Test
    fun `a tile written in two ways is one tile`() {
        assertEquals(
            listOf(BoxPull(Box.Base, listOf("01", "18")), BoxPull(Box.ProphecyOfKings, listOf("83a"))),
            pull("1 01 83A 83a60").boxes,
        )
    }

    @Test
    fun `empty places and home places are not tiles`() {
        assertEquals(2, pull("18 0 -1 46 0").count)
    }

    @Test
    fun `unknown ids are listed apart`() {
        val list = pull("18 999 nonsense 999")

        assertEquals(listOf("999", "nonsense"), list.unknown)
        assertEquals(1, list.count)
    }

    @Test
    fun `no map needs no tiles`() {
        assertEquals(PullList(emptyList(), emptyList()), pull(""))
    }
}
