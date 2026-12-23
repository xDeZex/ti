package orrery.game.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.catalog.Ruleset
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script
import orrery.testkit.game

class SetupAdviceTest {
    private val base = Ruleset(BASE_GAME, CATALOG)
    private val full = Ruleset(BASE_GAME.copy(pok = true), CATALOG)

    private fun seats(vararg factions: String?) = defaultSeats(factions.size).mapIndexed { index, seat ->
        seat.copy(faction = factions[index]?.let(::FactionId))
    }

    private fun codes(seats: List<Seat>, ruleset: Ruleset) = tableAdvice(seats, ruleset).map { it.code }

    private fun Script.codes(command: Command) = advise(state, state.setup.ruleset, state.command()).map { it.code }

    @Test
    fun `a sound table has no advice`() {
        assertEquals(emptyList(), codes(seats("sol", "hacan", null), base))
        assertEquals(emptyList(), codes(defaultSeats(8), full))
    }

    @Test
    fun `seven seats need Prophecy of Kings`() {
        assertEquals(listOf("seats_need_pok"), codes(defaultSeats(7), base))
    }

    @Test
    fun `taken colours and factions are named`() {
        val doubled = seats("sol", "sol", null).map { it.copy(color = PlayerColor.Red) }
        assertEquals(listOf("color_taken", "faction_taken"), codes(doubled, base))
    }

    @Test
    fun `the Keleres exclusions are advised`() {
        assertEquals(listOf("faction_excluded"), codes(seats("keleresm", "mentak", null), full))
        assertEquals(listOf("faction_variant_twice"), codes(seats("keleresm", "keleresx", null), full))
    }

    @Test
    fun `a faction outside the boxes is advised`() {
        assertEquals(listOf("faction_unavailable"), codes(seats("argent", null, null), base))
        assertEquals(listOf("faction_unavailable"), codes(seats("obsidian", null, null), full))
    }

    @Test
    fun `creating a game advises the same as its table`() {
        val state = GameState.initial(CATALOG)
        val events = createGame(defaultSeats(7), BASE_GAME, SeatId(0))
        assertEquals(listOf("seats_need_pok"), advise(state, state.setup.ruleset, events).map { it.code })
    }

    @Test
    fun `an edit is advised only for what it brings about`() {
        val play = game(seats = 3)
        assertEquals(listOf("color_taken"), play.codes { recolorSeat(BEN, PlayerColor.Red) })
        play.act { recolorSeat(BEN, PlayerColor.Red) }
        assertEquals(emptyList(), play.codes { renameSeat(BEN, "Benny") })
        assertEquals(listOf("faction_unavailable"), play.codes { setFaction(ANNA, FactionId("argent")) })
    }

    @Test
    fun `removing a box is advised for the factions it takes`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true)) {
            act { setFaction(ANNA, FactionId("argent")) }
        }
        assertEquals(listOf("faction_unavailable"), play.codes { editRuleset(BASE_GAME) })
    }
}
