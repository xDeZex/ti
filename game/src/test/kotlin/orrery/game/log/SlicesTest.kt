package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.game.agenda.AgendaState
import orrery.game.clock.ClockState
import orrery.game.frontier.FrontierState
import orrery.game.sheet.SheetsState
import orrery.testkit.CATALOG

class SlicesTest {
    @Test
    fun `every slice starts with its defaults, and two such are equal`() {
        val state = GameState.initial(CATALOG)
        assertEquals(AgendaState(), state.agenda)
        assertEquals(SheetsState(), state.sheets)
        assertEquals(FrontierState(), state.frontier)
        assertEquals(ClockState(), state.clock)
    }
}
