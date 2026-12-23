package orrery.galaxy

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import orrery.catalog.Box
import orrery.catalog.Catalog

class DraftTest {
    private val atlas = Atlas(Catalog.load())

    private fun draft(settings: DraftSettings = DraftSettings(seed = 7)) = checkNotNull(atlas.draft(settings))

    @Test
    fun `the same settings give the same draft`() {
        repeat(50) { seed ->
            val settings = DraftSettings(seed.toLong())
            assertEquals(draft(settings), draft(settings))
        }
    }

    @Test
    fun `the pool has the asked size, only factions of the boxes and none that is banned`() {
        val all = draft(DraftSettings(seed = 1, poolSize = 99))
        assertEquals(30, all.pool.size)
        assertEquals(17, draft(DraftSettings(seed = 1, boxes = Boxes(false, false), poolSize = 99)).pool.size)
        assertTrue(draft(DraftSettings(seed = 1, boxes = Boxes(false, false))).pool.all { it.box == Box.Base })
        repeat(50) { seed ->
            val pool = draft(DraftSettings(seed.toLong(), poolSize = 8, bans = setOf("sol", "hacan"))).pool
            assertEquals(8, pool.size)
            assertTrue(pool.none { it.id == "sol" || it.id == "hacan" })
        }
    }

    @Test
    fun `bans that leave fewer than six factions give no draft`() {
        val base = atlas.factions.filter { it.box == Box.Base }.map { it.id }
        val boxes = Boxes(false, false)
        assertNull(atlas.draft(DraftSettings(1, boxes, bans = base.drop(5).toSet())))
        assertNotNull(atlas.draft(DraftSettings(1, boxes, bans = base.drop(6).toSet())))
    }

    @Test
    fun `players pick in snake order, undo gives the turn back`() {
        var draft = draft()
        val order = draft.order
        assertEquals((0..5).toList(), order.sorted())
        val turns = mutableListOf<Int>()
        repeat(18) {
            turns += checkNotNull(draft.turn)
            draft = draft.pick(draft.legal().first())
        }
        assertEquals(order + order.reversed() + order, turns)
        assertTrue(draft.complete)
        assertNull(draft.turn)
        assertEquals(order.last(), draft.undo().turn)
        assertEquals(17, draft.undo().picks.size)
        assertEquals(draft(), draft().undo())
    }

    @Test
    fun `a player takes each kind once and nothing taken is taken again`() {
        val first = draft()
        val player = checkNotNull(first.turn)
        val after = first.pick(SlicePick(2))
        assertEquals(player, after.takenBy(SlicePick(2)))
        assertEquals(2, after.hand(player).slice)
        assertFalse(after.allows(SlicePick(2)))
        assertEquals(after, after.pick(SlicePick(2)))
        assertFalse(after.allows(PositionPick(7)))

        // After five more players the same one picks again, last of round one and first of round two.
        var draft = first
        listOf(0, 1, 2, 3, 4).forEach { draft = draft.pick(SlicePick(it)) }
        draft = draft.pick(PositionPick(1))
        assertFalse(draft.allows(PositionPick(2)), "already has a position")
        assertTrue(draft.allows(FactionPick(draft.pool.first().id)))
    }

    @Test
    fun `any run of legal picks ends with everyone holding one of each and a home for every faction`() {
        val boxes = listOf(Boxes(true, true), Boxes(true, false), Boxes(false, true), Boxes(false, false))
        boxes.forEach { box ->
            repeat(200) { seed ->
                val random = Random(seed)
                var draft = draft(DraftSettings(seed.toLong(), box, poolSize = 6 + seed % 3))
                while (!draft.complete) draft = draft.pick(draft.legal().random(random))
                val hands = (0..5).map(draft::hand)
                assertEquals(6, hands.mapNotNull { it.faction }.toSet().size)
                assertEquals((0..5).toList(), hands.mapNotNull { it.slice }.sorted())
                assertEquals((1..6).toList(), hands.mapNotNull { it.position }.sorted())
                val homes = hands.map { draft.homeOf(checkNotNull(it.faction))?.homeTile }
                assertEquals(6, homes.filterNotNull().toSet().size, "$box seed $seed: $hands")
            }
        }
    }

    @Test
    fun `a borrower picks one of the free homes, which its owner then cannot take, and undo frees it`() {
        var draft = draft(DraftSettings(seed = 1, poolSize = 99))
        val keleres = draft.pool.first { it.id == "keleres" }
        assertFalse(draft.allows(FactionPick("keleres")), "no home chosen")
        assertFalse(draft.allows(FactionPick("keleres", "sol")), "not a lender")
        assertFalse(draft.allows(FactionPick("sol", "mentak")), "has its own home")
        draft = draft.pick(FactionPick("mentak"))
        assertFalse(draft.allows(FactionPick("keleres", "mentak")))

        draft = draft.pick(FactionPick("keleres", "argent"))
        assertEquals("argent", draft.homeOf(keleres)?.id)
        assertFalse(draft.allows(FactionPick("argent")))
        assertFalse(draft.allows(FactionPick("keleres", "xxcha")), "already picked")
        assertNotNull(draft.takenBy(FactionPick("keleres")))
        assertTrue(draft.allows(FactionPick("xxcha")))

        draft = draft.undo()
        assertNull(draft.homeOf(keleres))
        assertTrue(draft.allows(FactionPick("argent")))
    }

    @Test
    fun `without Prophecy of Kings the Argent home is not on offer`() {
        val draft = draft(DraftSettings(seed = 1, boxes = Boxes(pok = false), poolSize = 99))
        val keleres = draft.pool.first { it.id == "keleres" }
        assertEquals(listOf("mentak", "xxcha"), draft.lendersOf(keleres).map { it.id }.sorted())
        assertFalse(draft.allows(FactionPick("keleres", "argent")))
    }

    /** With six on offer, borrowing from one of them would leave only five to pick. */
    @Test
    fun `a borrower cannot take a home that would leave too few factions`() {
        val draft = (0L..999).map { draft(DraftSettings(it, poolSize = 6)) }.first { six ->
            val ids = six.pool.map { it.id }
            "keleres" in ids && "mentak" in ids && "argent" !in ids
        }
        assertFalse(draft.allows(FactionPick("keleres", "mentak")))
        assertTrue(draft.allows(FactionPick("keleres", "argent")))
    }
}

internal fun Draft.legal(): List<Pick> = (
    pool.flatMap { faction ->
        val lenders = lendersOf(faction)
        if (lenders.isEmpty()) listOf(FactionPick(faction.id)) else lenders.map { FactionPick(faction.id, it.id) }
    } + slices.indices.map(::SlicePick) + (1..6).map(::PositionPick)
    ).filter(::allows)
