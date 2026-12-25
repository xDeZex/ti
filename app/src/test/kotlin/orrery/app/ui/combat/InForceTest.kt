package orrery.app.ui.combat

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test
import orrery.catalog.AgendaId
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.UnitType
import orrery.combat.Course
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.combat.shared
import orrery.game.agenda.Choice
import orrery.game.agenda.LawId
import orrery.game.event.LawEnacted
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.Script

class InForceTest {
    private fun table(): Script {
        val seats = defaultSeats(3).map { it.copy(faction = FactionId("sol").takeIf { _ -> it.id == ANNA }) }
        return Script(createGame(seats, BASE_GAME))
    }

    private fun Script.enact(card: String, elected: Choice) =
        act { listOf(LawEnacted(LawId(1), card, elected, AgendaId(card))) }

    private val prophecy = CombatModifierId("prophecy")

    @Test
    fun `Prophecy of Ixth goes with whoever holds it`() {
        val play = table()
        val before = play.state
        val entered = Matchup(attacker = Party().playedBy(before, ANNA))
        val given = before.givenTo(entered)

        play.enact("prophecy", Choice.Player(ANNA))

        assertEquals(setOf(prophecy), play.state.following(entered, given).attacker.modifiers)
        assertEquals(setOf(prophecy), Party().playedBy(play.state, ANNA).modifiers)
        assertEquals(emptySet(), Party(modifiers = setOf(prophecy)).playedBy(play.state, BEN).modifiers)
    }

    @Test
    fun `a shared battle of an app that knows no events is still read at a table that has one`() {
        val cosmic = BASE_GAME.copy(thundersEdge = true, galacticEvents = setOf(GalacticEventId("cosmic_phenomenae")))
        val state = Script(createGame(defaultSeats(3), cosmic)).state
        val nebula = CombatModifierId("nebula")
        val fleets = Matchup(
            attacker = Party(counts = mapOf(UnitType.Cruiser to 3)),
            defender = Party(counts = mapOf(UnitType.Cruiser to 3), modifiers = setOf(nebula)),
        )
        val fought = Course(checkNotNull(fleets.fight(CATALOG, seed = 1))).rollRound()
        val shared = assertNotNull(fought.shared())

        val read = CATALOG.tables(state).firstThatReads { shared.course(it, before = null) }

        assertEquals(fought.now, read.now)
        val offered = CATALOG.atTable(state).combatModifiers.single { it.id == nebula }
        assertEquals("Nebula +3", offered.name)
    }
}
