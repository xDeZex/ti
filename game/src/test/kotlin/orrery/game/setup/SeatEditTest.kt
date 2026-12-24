package orrery.game.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.FactionId
import orrery.game.PlayerColor
import orrery.game.event.GameCreated
import orrery.game.event.SeatEdited
import orrery.game.log.Act
import orrery.game.log.fold
import orrery.game.log.summary
import orrery.game.score.standings
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.HUGO
import orrery.testkit.Script
import orrery.testkit.game

class SeatEditTest {
    private fun Script.lastSummary() = summary(fold(CATALOG, log.liveActs.dropLast(1)), log.liveActs.last())

    @Test
    fun `a rename shows in queries and summaries`() {
        val play = game(seats = 3) { act { renameSeat(BEN, "  Benny ") } }
        assertEquals("Benny", play.state.nameOf(BEN))
        assertEquals("Benny", play.state.standings()[1].seat.name)
        assertEquals("Ben is now Benny", play.lastSummary())
        play.points(BEN, 1)
        assertEquals("Benny +1 VP", play.lastSummary())
    }

    @Test
    fun `a name of any length is shown cut off, never in the middle of a character`() {
        val long = "a".repeat(39) + "😀".repeat(1000)
        val play = game(seats = 3) { act { renameSeat(BEN, long) } }
        assertEquals("a".repeat(39), play.state.nameOf(BEN))
        assertEquals("Ben is now ${"a".repeat(39)}", play.lastSummary())
        val created = game(seats = 3).log.liveActs.first().events.filterIsInstance<GameCreated>().single()
        val seats = created.seats.map { it.copy(name = "n".repeat(300_000)) }
        val imported = fold(CATALOG, listOf(Act(0, listOf(created.copy(seats = seats)))))
        assertEquals(List(3) { "n".repeat(40) }, imported.setup.seats.map { it.name })
    }

    @Test
    fun `a new name is cut before it is written, and a change beyond the cut is none`() {
        val long = "n".repeat(45)
        val play = game(seats = 3) { act { renameSeat(BEN, long) } }
        assertEquals("n".repeat(40), play.log.liveActs.last().events.filterIsInstance<SeatEdited>().single().name)
        assertEquals(emptyList(), play.state.renameSeat(BEN, long + "m"))
        val created = createGame(play.state.setup.seats.map { it.copy(name = long) }, BASE_GAME)
        assertEquals(List(3) { "n".repeat(40) }, (created.single() as GameCreated).seats.map { it.name })
    }

    @Test
    fun `colour and faction are set and can be undone`() {
        val play = game(seats = 3)
        play.act { recolorSeat(ANNA, PlayerColor.Pink) }
        assertEquals("Anna is now pink", play.lastSummary())
        play.act { setFaction(ANNA, FactionId("sol")) }
        assertEquals("Anna plays The Federation of Sol", play.lastSummary())
        play.act { setFaction(ANNA, null) }
        assertEquals("Anna has no faction", play.lastSummary())
        play.undo()
        assertEquals(FactionId("sol"), play.state.seat(ANNA)?.faction)
        assertEquals(PlayerColor.Pink, play.state.seat(ANNA)?.color)
    }

    @Test
    fun `an edit that changes nothing leaves no act`() {
        val play = game(seats = 3) {
            act { renameSeat(ANNA, "Anna") }
            act { renameSeat(ANNA, "  ") }
            act { renameSeat(HUGO, "Zoe") }
            act { editRuleset(BASE_GAME) }
        }
        assertEquals(1, play.log.liveActs.size)
    }

    @Test
    fun `the ruleset is edited during a game`() {
        val play = game { act { editRuleset(BASE_GAME.copy(pok = true, vpTarget = 14)) } }
        assertEquals(true, play.state.setup.ruleset.config.pok)
        assertEquals(14, play.state.setup.ruleset.config.vpTarget)
        assertEquals("Prophecy of Kings added, Playing to 14 VP", play.lastSummary())
    }

    @Test
    fun `there is no ruleset to edit before a game`() {
        val state = fold(CATALOG, emptyList<Act>())
        assertEquals(emptyList(), state.editRuleset(BASE_GAME.copy(vpTarget = 14)))
    }
}
