package orrery.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import okio.FileSystem
import okio.Path.Companion.toPath
import orrery.catalog.AgendaId
import orrery.catalog.ExpeditionSliceId
import orrery.catalog.FactionId
import orrery.catalog.GalacticEventId
import orrery.catalog.ObjectiveId
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.catalog.StrategyCardId
import orrery.catalog.TechId
import orrery.catalog.VpSourceId
import orrery.game.GameId
import orrery.game.PlayerColor
import orrery.game.agenda.Choice
import orrery.game.clock.TimerRules
import orrery.game.clock.bank
import orrery.game.clock.countdown
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.fold
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.speaker
import orrery.game.round.zeroToken
import orrery.game.score.VpSource
import orrery.game.score.standings
import orrery.game.sheet.Counter
import orrery.game.sheet.LeaderStatus
import orrery.game.sheet.sheet
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.DAN
import orrery.testkit.EVE
import orrery.testkit.FINN

/**
 * Games as released versions wrote them: each file in `logs/` was made by that tag's own code, and is never edited.
 * What that version showed is written down here, and every later version has to show the same. Clock times are left
 * out, but not the turn timer's banks.
 */
class SavedLogsTest {
    private val files = GameFiles(FileSystem.RESOURCES, "/logs".toPath())

    private fun load(name: String): Pair<GameLog, GameState> {
        val saved = files.load(GameId(name))
        assertFalse(saved.torn)
        assertFalse(saved.readOnly, "line ${saved.unreadableLine} cannot be read")
        return saved.log to fold(CATALOG, saved.log.liveActs)
    }

    private fun GameState.table() = standings().associate { it.seat.name to it.points }

    @Test
    fun `every saved log has its expectations here`() {
        assertEquals(
            listOf("v165-timer", "v23-evening", "v28-evening", "v34-edge", "v34-evening"),
            files.ids().map { it.value }.sorted(),
        )
    }

    @Test
    fun `a game of v23, with single undo and redo`() {
        val (log, game) = load("v23-evening")

        assertEquals(17, log.liveActs.size)
        assertEquals(mapOf("Anna" to 1, "Ben" to 2, "Cleo" to 0, "Dan" to 1, "Eve" to 1, "Finn" to 2), game.table())
        assertEquals(2, game.round.number)
        assertEquals(Phase.Action, game.round.phase)
        assertEquals(EVE, game.activeSeat())
        assertEquals(CLEO, game.speaker())
        assertEquals(listOf(CLEO), game.round.passed.toList())
        assertEquals(
            listOf(
                VpSource.Manual(),
                VpSource.Manual(),
                VpSource.Manual(),
                VpSource.Custodians,
                VpSource.Objective(ObjectiveId("corner")),
                VpSource.Named(VpSourceId("mutiny")),
            ),
            game.score.grants.map { it.source },
        )
        assertNull(game.score.winner)
    }

    @Test
    fun `a game of v28, with cards, sheets, agendas and a rewind`() {
        val (log, game) = load("v28-evening")

        assertEquals(71, log.liveActs.size)
        assertEvening(game, "Finn")
        assertEquals(List<FactionId?>(6) { null }, game.setup.seats.map { it.faction })
        assertEquals(10, game.setup.ruleset.config.vpTarget)
        assertEquals(listOf(TechId("amd")), game.sheet(ANNA).gained)
        assertNull(game.score.winner)
    }

    @Test
    fun `a finished game of v34, with an edited table and the clock`() {
        val (log, game) = load("v34-evening")

        assertEquals(81, log.liveActs.size)
        assertEvening(game, "Hugo")
        assertEquals(
            listOf(FactionId("sol"), null, null, null, FactionId("arborec"), null),
            game.setup.seats.map { it.faction },
        )
        assertEquals(PlayerColor.entries.last(), game.setup.seats.last().color)
        assertEquals(14, game.setup.ruleset.config.vpTarget)
        assertEquals(ANNA, game.score.winner)
        assertFalse(game.clock.paused)
    }

    /** The round that the evenings of v28 and v34 both played. */
    private fun assertEvening(game: GameState, sixth: String) {
        assertEquals(mapOf("Anna" to 2, "Ben" to 2, "Cleo" to 0, "Dan" to 1, "Eve" to 2, sixth to 0), game.table())
        assertEquals(2, game.round.number)
        assertEquals(Phase.Strategy, game.round.phase)
        assertNull(game.activeSeat())
        assertEquals(DAN, game.speaker())
        assertEquals(EVE, game.zeroToken())
        assertEquals(
            mapOf(
                StrategyCardId("imperial") to DAN,
                StrategyCardId("technology") to EVE,
                StrategyCardId("leadership") to FINN,
                StrategyCardId("diplomacy") to ANNA,
            ),
            game.round.picks,
        )
        assertEquals(listOf(ObjectiveId("corner")), game.score.revealed)
        assertEquals(mapOf(CLEO to 2), game.score.secretCounts)
        assertEquals(
            listOf(
                AgendaId("committee") to Choice.Player(CLEO),
                AgendaId("regulations") to Choice.For,
            ),
            game.agenda.laws.map { it.card to it.elected },
        )
        assertEquals(
            listOf("Committee Formation", "Fleet Regulations", "House rule"),
            game.agenda.resolved.map { it.agenda.name },
        )
        assertNull(game.agenda.open)

        assertEquals(mapOf(Counter.TradeGoods to 3), game.sheet(ANNA).counters)
        assertEquals(mapOf(Counter.Commodities to 2), game.sheet(BEN).counters)
        assertEquals(listOf(TechId("gd")), game.sheet(BEN).lost.toList())
        assertEquals(mapOf(PlanetId("abyz") to true), game.sheet(CLEO).planets)
        assertEquals(listOf(PlanetId("ang")), game.sheet(CLEO).planetsLost.toList())
        assertEquals(listOf(RelicId("obsidian")), game.sheet(DAN).relics)
        assertEquals(mapOf("arborechero" to LeaderStatus.Purged), game.sheet(EVE).leaders)
        assertEquals("owes two trade goods", game.sheet(FINN).note)
    }

    @Test
    fun `a game of v34 with Thunder's Edge, stopped in the middle of a vote`() {
        val (log, game) = load("v34-edge")

        assertEquals(37, log.liveActs.size)
        assertEquals(mapOf("Anna" to 0, "Ben" to 2, "Cleo" to 2, "Dan" to 1), game.table())
        assertEquals(1, game.round.number)
        assertEquals(Phase.Agenda, game.round.phase)
        assertNull(game.activeSeat())
        assertEquals(DAN, game.speaker())
        assertEquals(setOf(GalacticEventId("age_commerce")), game.setup.ruleset.config.galacticEvents)
        assertEquals(
            mapOf(
                ExpeditionSliceId("resources") to DAN,
                ExpeditionSliceId("influence") to BEN,
                ExpeditionSliceId("trade_goods") to CLEO,
            ),
            game.frontier.claims.mapValues { it.value.seat },
        )
        assertEquals(mapOf(ANNA to true, BEN to true, CLEO to true, DAN to true), game.frontier.breakthroughs)
        assertEquals(true, game.frontier.fractureOpen)
        assertEquals(ANNA to 1, game.frontier.lastRoll?.let { it.seat to it.value })
        assertEquals("Keep it", game.agenda.open?.name)
        assertEquals(listOf(Choice.Against), game.agenda.open?.riders?.map { it.prediction })
        assertEquals(listOf("Which planet" to Choice.Named("Bereg")), game.agenda.laws.map { it.name to it.elected })
    }

    @Test
    fun `a game of v165 on the turn timer, with banks changed, clocks restarted, undo and a pause`() {
        val (log, _) = load("v165-timer")
        // The timer counts the time to and from undo and redo too, so it needs every record.
        val game = fold(CATALOG, log)
        val last = 5_481_000L

        assertEquals(30, log.liveActs.size)
        assertEquals(2, game.round.number)
        assertEquals(Phase.Strategy, game.round.phase)
        assertEquals(TimerRules(120_000, 60_000, 240_000, 300_000, 60_000), game.clock.timer.rules)
        assertEquals(listOf(257_000L, 266_000L, 84_000L), listOf(ANNA, BEN, CLEO).map { game.bank(it, last) })
        val cleo = game.countdown(last + 90_000)
        assertEquals(CLEO, cleo?.decision?.seat)
        assertEquals(0, cleo?.allowance)
        assertEquals(54_000, cleo?.bank)
    }
}
