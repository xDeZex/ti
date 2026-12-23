package orrery.galaxy

import kotlin.random.Random
import kotlin.test.assertEquals
import org.junit.Test
import orrery.catalog.Catalog

/**
 * A draft in progress is saved as its settings and picks and dealt again from the seed, so what a seed
 * deals must never change. A failure here means drafts on users' devices would change: the order of the
 * Random calls, or the content they draw from, differs. Do not re-record these values to make it pass.
 */
class DealPinTest {
    private val atlas = Atlas(Catalog.load())

    private fun assertDealt(settings: DraftSettings, order: List<Int>, pool: List<String>, slices: List<Slice>) {
        val draft = checkNotNull(atlas.draft(settings))
        assertEquals(order, draft.order)
        assertEquals(pool, draft.pool.map { it.id })
        assertEquals(slices, draft.slices)
    }

    @Test
    fun `every box and the default pool`() {
        assertDealt(
            DraftSettings(seed = 7),
            order = listOf(3, 2, 5, 4, 0, 1),
            pool = listOf(
                "arborec", "letnev", "keleres", "deepwrought", "ghost", "l1z1x", "sardakk", "jolnar", "winnu",
            ),
            slices = listOf(
                Slice(listOf("22", "116", "108", "43", "33"), 7, 7),
                Slice(listOf("23", "99", "50", "110", "77"), 8, 7),
                Slice(listOf("48", "60", "114", "26", "37"), 6, 8),
                Slice(listOf("80", "19", "40", "74", "71"), 8, 8),
                Slice(listOf("24", "49", "30", "75", "46"), 8, 8),
                Slice(listOf("42", "72", "97", "67", "63"), 7, 8),
            ),
        )
    }

    @Test
    fun `the base game alone`() {
        assertDealt(
            DraftSettings(seed = 2024, boxes = Boxes(pok = false, thundersEdge = false)),
            order = listOf(5, 1, 0, 2, 3, 4),
            pool = listOf("saar", "muaat", "hacan", "sol", "mentak", "naalu", "sardakk", "xxcha", "yin"),
            slices = listOf(
                Slice(listOf("19", "34", "45", "49", "27"), 7, 8),
                Slice(listOf("31", "32", "40", "47", "30"), 7, 7),
                Slice(listOf("42", "28", "26", "36", "39"), 8, 7),
                Slice(listOf("41", "25", "37", "43", "33"), 6, 9),
                Slice(listOf("23", "46", "48", "35", "22"), 8, 7),
                Slice(listOf("24", "44", "50", "29", "38"), 7, 8),
            ),
        )
    }

    @Test
    fun `without Thunder's Edge`() {
        assertDealt(
            DraftSettings(seed = 3, boxes = Boxes(thundersEdge = false), poolSize = 7),
            order = listOf(1, 4, 2, 5, 0, 3),
            pool = listOf("letnev", "saar", "ghost", "naalu", "nekro", "nomad", "yssaril"),
            slices = listOf(
                Slice(listOf("76", "78", "19", "80", "30"), 6, 9),
                Slice(listOf("34", "20", "67", "47", "21"), 7, 7),
                Slice(listOf("75", "68", "59", "63", "41"), 8, 8),
                Slice(listOf("77", "73", "45", "66", "69"), 7, 9),
                Slice(listOf("70", "62", "50", "49", "23"), 7, 7),
                Slice(listOf("72", "46", "28", "25", "39"), 8, 7),
            ),
        )
    }

    @Test
    fun `without Prophecy of Kings and with bans`() {
        assertDealt(
            DraftSettings(
                seed = 4,
                boxes = Boxes(pok = false),
                poolSize = 8,
                bans = setOf("sol", "hacan"),
            ),
            order = listOf(4, 0, 3, 5, 1, 2),
            pool = listOf("saar", "crimson", "muaat", "firmament", "ghost", "l1z1x", "winnu", "xxcha"),
            slices = listOf(
                Slice(listOf("29", "33", "50", "108", "114"), 7, 8),
                Slice(listOf("19", "115", "32", "44", "27"), 8, 7),
                Slice(listOf("38", "47", "116", "99", "30"), 8, 8),
                Slice(listOf("35", "109", "49", "113", "101"), 8, 7),
                Slice(listOf("24", "36", "45", "20", "41"), 6, 8),
                Slice(listOf("34", "23", "117", "106", "39"), 6, 9),
            ),
        )
    }

    /** Seed 4 offers Keleres among the first six along with all its lenders, so the seventh takes its place. */
    @Test
    fun `a borrower with no home outside a pool of six is replaced`() {
        val offered = setOf("keleres", "mentak", "xxcha", "argent", "sol", "hacan", "arborec", "letnev")
        val bans = atlas.factions.map { it.id }.toSet() - offered
        assertDealt(
            DraftSettings(seed = 4, poolSize = 6, bans = bans),
            order = listOf(1, 0, 3, 2, 4, 5),
            pool = listOf("argent", "letnev", "hacan", "sol", "mentak", "xxcha"),
            slices = listOf(
                Slice(listOf("20", "50", "39", "23", "72"), 8, 7),
                Slice(listOf("71", "117", "73", "70", "45"), 6, 9),
                Slice(listOf("78", "77", "110", "59", "102"), 8, 7),
                Slice(listOf("114", "21", "43", "69", "64"), 8, 8),
                Slice(listOf("47", "106", "115", "34", "109"), 7, 9),
                Slice(listOf("67", "80", "29", "33", "22"), 7, 8),
            ),
        )
    }

    /** The number after the deal pins how many Random calls it took. */
    @Test
    fun `a seeded slices deal`() {
        val random = Random(42)
        assertEquals(
            listOf(
                Slice(listOf("75", "24", "49", "20", "48"), 7, 7),
                Slice(listOf("102", "71", "79", "106", "40"), 7, 7),
                Slice(listOf("99", "115", "103", "28", "114"), 6, 8),
                Slice(listOf("37", "62", "26", "78", "42"), 7, 9),
                Slice(listOf("19", "47", "80", "72", "105"), 8, 7),
                Slice(listOf("73", "32", "67", "30", "45"), 6, 9),
            ),
            atlas.slices(Boxes(), random),
        )
        assertEquals(-1199374965310376029L, random.nextLong())
    }
}
