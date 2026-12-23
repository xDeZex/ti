package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.catalog.FactionId
import orrery.catalog.Objective
import orrery.game.SeatId
import orrery.game.event.AgendaOpened
import orrery.game.event.AgendaResolved
import orrery.game.event.GameEvent
import orrery.game.event.VoteCast
import orrery.game.log.Act
import orrery.game.log.Command
import orrery.game.log.advise
import orrery.game.log.summary
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider
import orrery.testkit.vote

class AgendaTest {
    @Test
    fun `voting starts left of the speaker and the speaker votes last`() {
        for (seats in listOf(3, 6, 8)) {
            for (speaker in 0 until seats) {
                val expected = (1..seats).map { SeatId((speaker + it) % seats) }
                assertEquals(expected, game(seats, speaker = SeatId(speaker)).state.votingOrder())
            }
        }
    }

    @Test
    fun `Argent votes first, also as speaker`() {
        for (seats in listOf(3, 6, 8)) {
            for (speaker in 0 until seats) {
                val order = factionGame(seats, SeatId(speaker), BEN to "argent").state.votingOrder()
                val others = (1..seats).map { SeatId((speaker + it) % seats) } - BEN
                assertEquals(listOf(BEN) + others, order)
            }
        }
    }

    @Test
    fun `Nekro is left out and is warned when voting all the same`() {
        val play = factionGame(3, ANNA, BEN to "nekro")
        play.openAgenda()
        assertEquals(listOf(CLEO, ANNA), play.state.votingOrder())
        assertEquals(CLEO, play.state.voter())
        val events = listOf(VoteCast(BEN, Choice.For, 2))
        val advice = advise(play.state, play.state.setup.ruleset, events)
        assertEquals(listOf("agenda.cannotVote"), advice.map { it.code })
    }

    @Test
    fun `a full vote is tallied and its outcome recorded`() {
        val play = game(seats = 3) {
            agendaPhase()
            openAgenda("  Mutiny ")
            vote(Choice.For, 4)
            vote(Choice.Against, 1)
            abstain()
        }
        assertNull(play.state.voter())
        assertEquals(mapOf(Choice.For to 4, Choice.Against to 1), play.state.tally())
        assertEquals(listOf<Choice>(Choice.For), play.state.leading())
        play.resolve(Choice.For)
        val votes = listOf(Vote(BEN, Choice.For, 4), Vote(CLEO, Choice.Against, 1), Vote(ANNA, null, 0))
        assertEquals(
            listOf(Resolution(1, OpenAgenda("Mutiny", votes = votes), Choice.For)),
            play.state.agendasThisRound(),
        )
        assertNull(play.state.agenda.open)
        play.nextRound()
        assertEquals(emptyList(), play.state.agendasThisRound())
    }

    @Test
    fun `a tie and no votes at all leave both outcomes leading`() {
        val play = game(seats = 3) { openAgenda() }
        assertEquals(listOf(Choice.For, Choice.Against), play.state.leading())
        play.vote(Choice.For, 3)
        play.vote(Choice.Against, 3)
        assertEquals(listOf(Choice.For, Choice.Against), play.state.leading())
    }

    @Test
    fun `taps that make no sense leave no act`() {
        val play = game(seats = 3) {
            vote(Choice.For, 2)
            abstain()
            resolve(Choice.For)
        }
        assertEquals(1, play.log.records.size)
        play.openAgenda()
        play.openAgenda("Another")
        play.vote(Choice.For, 0)
        assertEquals(2, play.log.records.size)
    }

    @Test
    fun `events that make no sense change nothing`() {
        val play = game(seats = 3) {
            openAgenda()
            vote(Choice.For, 2)
        }
        val before = play.state.agenda
        play.act {
            listOf(
                AgendaOpened("Another"),
                VoteCast(BEN, Choice.Against, 1),
                VoteCast(SeatId(9), Choice.For, 1),
                VoteCast(CLEO, Choice.For, -1),
            )
        }
        assertEquals(before, play.state.agenda)
        play.resolve(Choice.For)
        val resolved = play.state.agenda
        play.act { listOf(AgendaResolved(Choice.Against), VoteCast(CLEO, Choice.For, 1)) }
        assertEquals(resolved, play.state.agenda)
    }

    @Test
    fun `a vote out of turn counts but is warned about`() {
        val play = game(seats = 3) { openAgenda() }
        val events = listOf(VoteCast(ANNA, Choice.For, 2))
        val advice = advise(play.state, play.state.setup.ruleset, events)
        assertEquals(listOf("agenda.outOfTurn"), advice.map { it.code })
        play.act { events }
        assertEquals(2, play.state.tally()[Choice.For])
        assertEquals(BEN, play.state.voter())
    }

    @Test
    fun `undo takes back a resolution and then a vote`() {
        val play = game(seats = 3) {
            openAgenda()
            vote(Choice.For, 2)
            resolve(Choice.For)
        }
        play.undo()
        assertEquals(CLEO, play.state.voter())
        assertEquals(emptyList(), play.state.agendasThisRound())
        play.undo()
        assertEquals(BEN, play.state.voter())
        play.redo()
        assertEquals(CLEO, play.state.voter())
    }

    @Test
    fun `acts are summed up in words`() {
        val play = game(seats = 3) { openAgenda() }
        fun said(vararg events: GameEvent) = summary(play.state, Act(play.now, events.toList()))
        assertEquals("Ben voted 4 For", said(VoteCast(BEN, Choice.For, 4)))
        assertEquals("Ben abstained", said(VoteCast(BEN)))
        assertEquals("Against won", said(AgendaResolved(Choice.Against)))
        assertEquals("Mutiny: Agenda opened", summary(game(seats = 3).state, Act(0, listOf(AgendaOpened("Mutiny")))))
    }

    @Test
    fun `any player can be elected, the speaker included`() {
        val play = game(seats = 3) { openCard("arbiter") }
        assertEquals(listOf(ANNA, BEN, CLEO).map { Choice.Player(it) }, play.state.choices())
        assertEquals(emptyMap(), play.state.tally())
        assertEquals(emptyList(), play.state.leading())
        assertEquals(emptyList(), play.state.suggestions(""))
        play.vote(Choice.Player(ANNA), 4)
        play.vote(Choice.Player(CLEO), 4)
        assertEquals(listOf<Choice>(Choice.Player(ANNA), Choice.Player(CLEO)), play.state.leading())
        play.vote(Choice.Player(CLEO), 1)
        assertEquals(listOf<Choice>(Choice.Player(CLEO)), play.state.leading())
        play.resolve(Choice.Player(CLEO))
        assertEquals(Choice.Player(CLEO), play.state.agendasThisRound().single().outcome)
    }

    @Test
    fun `typed names are elected, and a blank one is not a choice`() {
        val play = game(seats = 3) { openAgenda("Mining", outcome = AgendaOutcome.ElectPlanet) }
        assertEquals(emptyList(), play.state.choices())
        assertEquals(emptyList(), play.state.leading())
        play.vote(Choice.Named("  "), 2)
        play.act { listOf(VoteCast(BEN, Choice.Named(""), 2), VoteCast(BEN, Choice.Player(SeatId(7)), 2)) }
        assertEquals(BEN, play.state.voter())
        play.vote(Choice.Named("Bereg"), 2)
        play.vote(Choice.Named(" Bereg "), 1)
        play.vote(Choice.Named("Jord"), 3)
        val both = listOf<Choice>(Choice.Named("Bereg"), Choice.Named("Jord"))
        assertEquals(both, play.state.choices())
        assertEquals(both, play.state.leading())
        play.resolve(Choice.Named("Jord"))
        assertNull(play.state.agenda.open)
    }

    @Test
    fun `planets suggested are those the card allows`() {
        fun suggested(card: String, typed: String) = game(seats = 3) { openCard(card) }.state.suggestions(typed)
        assertEquals(listOf("Bereg"), suggested("core_mining", "bere"))
        assertEquals(emptyList(), suggested("demilitarized_zone", "bereg"))
        assertEquals(listOf("Jord"), suggested("disarmament", "jord"))
        assertEquals(emptyList(), suggested("redistribution", "jord"))
        assertEquals(emptyList(), suggested("redistribution", "mecatol"))
        assertEquals(listOf("Mecatol Rex"), suggested("disarmament", "mecatol"))
    }

    @Test
    fun `strategy cards and secret objectives are suggested by name`() {
        val cards = game(seats = 3) { openCard("crisis") }.state
        assertEquals(cards.setup.ruleset.strategyCards().map { it.name }, cards.suggestions(""))
        val secrets = game(seats = 3) { openCard("classified") }.state
        val names = secrets.setup.ruleset.objectives().filter { it.type == Objective.Type.Secret }.map { it.name }
        assertEquals(names.sorted(), secrets.suggestions(""))
    }

    @Test
    fun `every card in the catalog can be opened`() {
        for (card in CATALOG.agendas) {
            val open = game(seats = 3) { openCard(card.id.value) }.state.agenda.open
            assertEquals(OpenAgenda(card.name, card.id, card.type, card.outcome), open)
        }
    }

    @Test
    fun `cards are searched by name among those the boxes hold`() {
        val state = game(seats = 3).state
        val all = state.agendaCards()
        assertEquals(all.map { it.name }.sorted(), all.map { it.name })
        assertEquals(listOf("Conventions of War", "Minister of War"), state.agendaCards("OF WAR").map { it.name })
        assertEquals(emptyList(), state.agendaCards("Political Censure"))
    }

    @Test
    fun `elections are summed up in words`() {
        val play = game(seats = 3) { openCard("arbiter") }
        fun said(vararg events: GameEvent) = summary(play.state, Act(play.now, events.toList()))
        assertEquals("Ben voted 4 for Anna", said(VoteCast(BEN, Choice.Player(ANNA), 4)))
        assertEquals("Ben voted 2 for Mecatol Rex", said(VoteCast(BEN, Choice.Named("Mecatol Rex"), 2)))
        assertEquals("Imperial Arbiter: Anna elected", said(AgendaResolved(Choice.Player(ANNA))))
    }

    @Test
    fun `a second tap for the same voter does nothing`() {
        val play = game(seats = 3) { openAgenda() }
        play.vote(Choice.For, 4, BEN)
        play.vote(Choice.For, 4, BEN)
        play.abstain(BEN)
        play.vote(Choice.For, 4, SeatId(8))
        assertEquals(3, play.log.records.size)
        assertEquals(CLEO, play.state.voter())
    }

    @Test
    fun `only a vote out of turn or by a faction that does not vote is advised`() {
        val play = factionGame(3, ANNA, BEN to "nekro")
        fun advised(command: Command) =
            advise(play.state, play.state.setup.ruleset, play.state.command()).map { it.code }
        assertEquals(emptyList(), advised { openAgenda() })
        play.openAgenda(type = AgendaType.Law)
        assertEquals(emptyList(), advised { castVote(Choice.For, 2, CLEO) })
        assertEquals(emptyList(), advised { abstain(CLEO) })
        assertEquals(emptyList(), advised { playRider(ANNA, Choice.For, imperial = true) })
        play.rider(ANNA, Choice.For, imperial = true)
        assertEquals(emptyList(), advised { resolveAgenda(Choice.For) })
        assertEquals(listOf("agenda.outOfTurn"), advised { abstain(ANNA) })
        assertEquals(listOf("agenda.cannotVote"), advised { abstain(BEN) })
    }

    private fun factionGame(seats: Int, speaker: SeatId, vararg factions: Pair<SeatId, String>): Script {
        val chosen = factions.toMap()
        val players = defaultSeats(seats).map { seat -> seat.copy(faction = chosen[seat.id]?.let(::FactionId)) }
        return Script(createGame(players, BASE_GAME, speaker))
    }
}
