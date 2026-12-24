package orrery.game.log

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.StrategyCardId
import orrery.game.agenda.Choice
import orrery.game.agenda.abstain
import orrery.game.agenda.castVote
import orrery.game.agenda.changeVote
import orrery.game.agenda.onTable
import orrery.game.agenda.playRider
import orrery.game.agenda.resolveAgenda
import orrery.game.clock.leaveOutAway
import orrery.game.event.GameEvent
import orrery.game.event.Passed
import orrery.game.event.PhaseEntered
import orrery.game.event.TurnEnded
import orrery.game.frontier.claimSlice
import orrery.game.frontier.expedition
import orrery.game.frontier.giveStyx
import orrery.game.frontier.loseStyx
import orrery.game.frontier.setFractureOpen
import orrery.game.frontier.styxHolder
import orrery.game.round.Phase
import orrery.game.round.activeSeat
import orrery.game.round.answerSecondary
import orrery.game.round.closeSecondaries
import orrery.game.round.endTurn
import orrery.game.round.giveCard
import orrery.game.round.giveSpeaker
import orrery.game.round.giveZeroToken
import orrery.game.round.pass
import orrery.game.round.pick
import orrery.game.round.pickingSeat
import orrery.game.round.play
import orrery.game.round.putCardBack
import orrery.game.round.swapCards
import orrery.game.round.turnId
import orrery.game.round.turnUp
import orrery.game.score.adjustPoints
import orrery.game.score.endGame
import orrery.game.score.hasScored
import orrery.game.score.reveal
import orrery.game.score.standings
import orrery.game.score.stopGame
import orrery.game.score.toggleScore
import orrery.game.score.unrevealed
import orrery.game.score.winnerChoices
import orrery.game.setup.renameSeat
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.gainRelic
import orrery.game.sheet.relicsFor
import orrery.game.sheet.searchPlanets
import orrery.game.sheet.setNote
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.resolve
import orrery.testkit.vote

/** A command runs on the state that is there, which may have moved on from the one its screen showed. */
class StaleScreenTest {
    private val leadership = StrategyCardId("leadership")
    private val diplomacy = StrategyCardId("diplomacy")
    private val nothing = emptyList<GameEvent>()

    @Test
    fun `End turn tapped twice ends one turn of the seat that is alone in the round`() {
        val play = game(seats = 3) { repeat(2) { pass() } }
        val shown = play.state.turnId()
        play.act { endTurn(CLEO, shown) }

        assertEquals(CLEO, play.state.activeSeat())
        assertEquals(nothing, play.state.endTurn(CLEO, shown))
        assertEquals(listOf<GameEvent>(TurnEnded(CLEO)), play.state.endTurn(CLEO, play.state.turnId()))
    }

    @Test
    fun `a pass is for the turn the screen showed, also when the seat is on again`() {
        val play = game(seats = 3) { repeat(2) { pass() } }
        val shown = play.state.turnId()
        play.act { endTurn(CLEO, shown) }

        assertEquals(nothing, play.state.pass(CLEO, shown))
        assertEquals(listOf(Passed(CLEO), PhaseEntered(Phase.Status)), play.state.pass(CLEO, play.state.turnId()))
    }

    @Test
    fun `a pick is for the seat the screen showed`() {
        val play = game(seats = 3, startIn = Phase.Strategy) { pick(1) }

        assertEquals(nothing, play.state.pick(diplomacy, ANNA))
        assertEquals(BEN, play.state.pickingSeat())
    }

    @Test
    fun `a card is played by the seat the screen showed it to`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 3, 2, 4, 5, 6)
            startActionPhase()
        }
        play.act { giveCard(leadership, BEN) }

        assertEquals(BEN, play.state.activeSeat())
        assertEquals(nothing, play.state.play(leadership, ANNA))
    }

    @Test
    fun `an answer and Everyone's done are for the card the screen showed`() {
        val play = game(seats = 3, startIn = Phase.Strategy) {
            pick(1, 3, 2, 4, 5, 6)
            startActionPhase()
            play(1)
            everyonesDone()
            endTurn()
            play(2)
        }

        assertEquals(nothing, play.state.answerSecondary(ANNA, true, leadership))
        assertEquals(nothing, play.state.closeSecondaries(leadership))
    }

    @Test
    fun `a note is not written over one the screen had not seen`() {
        val play = game(seats = 3) { act { setNote(ANNA, "owes Ben 2") } }

        assertEquals(nothing, play.state.setNote(ANNA, "likes Mecatol", from = ""))
        assertEquals(1, play.state.setNote(ANNA, "likes Mecatol", from = "owes Ben 2").size)
    }

    @Test
    fun `a name is not written over one the screen had not seen`() {
        val play = game(seats = 3) { act { renameSeat(ANNA, "Ada") } }

        assertEquals(nothing, play.state.renameSeat(ANNA, "Anne", from = "Anna"))
    }

    @Test
    fun `a tap on the grid does not take back a point scored meanwhile`() {
        val play = game(seats = 3)
        val objective = play.state.unrevealed().first().id
        play.reveal(objective)
        play.score(ANNA, objective)

        assertEquals(true, play.state.hasScored(ANNA, objective))
        assertEquals(nothing, play.state.toggleScore(ANNA, objective, scored = false))
    }

    @Test
    fun `Styx is lost by the holder the screen showed`() {
        val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = true, thundersEdge = true)) {
            act { giveStyx(ANNA) }
            act { giveStyx(BEN) }
        }

        assertEquals(BEN, play.state.styxHolder())
        assertEquals(nothing, play.state.loseStyx(ANNA))
    }

    @Test
    fun `an act on an agenda does nothing to the next one`() {
        val play = game(seats = 3) {
            agendaPhase()
            openAgenda("First")
        }
        val shown = play.state.onTable()
        play.abstain()
        play.abstain()
        play.abstain()
        play.resolve(Choice.For)
        play.openAgenda("Second")

        assertEquals(nothing, play.state.castVote(Choice.For, 3, BEN, shown))
        assertEquals(nothing, play.state.abstain(BEN, shown))
        assertEquals(nothing, play.state.playRider(BEN, Choice.For, on = shown))
        assertEquals(nothing, play.state.resolveAgenda(Choice.For, on = shown))
        play.vote(Choice.For, 2, BEN)
        assertEquals(nothing, play.state.changeVote(Choice.Against, 2, BEN, shown))
    }

    @Test
    fun `the time away is left out only while nobody has acted since`() {
        val play = game(seats = 3)
        val shown = play.state.clock.lastAt
        play.endTurn()

        assertEquals(nothing, play.state.leaveOutAway(600_000, askedAt = shown))
        assertEquals(1, play.state.leaveOutAway(600_000, askedAt = play.state.clock.lastAt).size)
    }

    private val expansions = BASE_GAME.copy(pok = true, thundersEdge = true)

    @Test
    fun `a slice is not taken from a claimant the screen had not seen`() {
        val play = game(seats = 3, ruleset = expansions)
        val slice = play.state.expedition().first().slice.id
        play.act { claimSlice(ANNA, slice) }

        assertEquals(nothing, play.state.claimSlice(BEN, slice, from = null))
        assertEquals(nothing, play.state.claimSlice(BEN, slice, from = CLEO))
        assertEquals(false, play.state.claimSlice(BEN, slice, from = ANNA).isEmpty())
    }

    @Test
    fun `Styx is taken only from the holder the screen showed`() {
        val play = game(seats = 3, ruleset = expansions) { act { giveStyx(ANNA) } }

        assertEquals(nothing, play.state.giveStyx(BEN, from = null))
        assertEquals(false, play.state.giveStyx(BEN, from = ANNA).isEmpty())
    }

    @Test
    fun `a planet and a relic are taken only from whom the screen showed`() {
        val play = game(seats = 3, ruleset = expansions)
        val planet = play.state.searchPlanets("a").first().id
        val relic = play.state.relicsFor(ANNA).first().id
        play.act { gainPlanet(ANNA, planet) }
        play.act { gainRelic(ANNA, relic) }

        assertEquals(nothing, play.state.gainPlanet(BEN, planet, from = null))
        assertEquals(nothing, play.state.gainRelic(BEN, relic, from = null))
        assertEquals(false, play.state.gainPlanet(BEN, planet, from = ANNA).isEmpty())
        assertEquals(false, play.state.gainRelic(BEN, relic, from = ANNA).isEmpty())
    }

    @Test
    fun `a strategy card is moved only from the holder the screen showed, and a swap is not swapped back`() {
        val play = game(seats = 3, startIn = Phase.Strategy) { pick(1, 3) }
        val politics = StrategyCardId("politics")
        play.act { swapCards(leadership, politics) }

        assertEquals(nothing, play.state.swapCards(leadership, politics, from = ANNA, with = BEN))
        assertEquals(nothing, play.state.giveCard(leadership, CLEO, from = ANNA))
        assertEquals(nothing, play.state.putCardBack(leadership, from = ANNA))
        assertEquals(1, play.state.putCardBack(leadership, from = BEN).size)
    }

    @Test
    fun `a token is moved only from where the screen showed it`() {
        val play = game(seats = 3) { act { giveSpeaker(BEN) } }

        assertEquals(nothing, play.state.giveSpeaker(CLEO, from = ANNA))
        assertEquals(false, play.state.giveSpeaker(CLEO, from = BEN).isEmpty())
        assertEquals(nothing, play.state.giveZeroToken(CLEO, from = ANNA))
    }

    @Test
    fun `the turn is not set back over one the screen had not seen`() {
        val play = game(seats = 3)
        val shown = play.state.turnId()
        play.endTurn()

        assertEquals(nothing, play.state.setActiveSeat(CLEO, from = ANNA, turn = shown))
        assertEquals(1, play.state.setActiveSeat(CLEO, from = BEN, turn = play.state.turnId()).size)
    }

    @Test
    fun `the Fracture opened elsewhere is not closed by a screen that showed it closed`() {
        val play = game(seats = 3, ruleset = expansions) { act { setFractureOpen(true) } }

        assertEquals(nothing, play.state.setFractureOpen(false, wasOpen = false))
        assertEquals(1, play.state.setFractureOpen(false, wasOpen = true).size)
    }

    @Test
    fun `two who reveal at once turn up one objective`() {
        val play = game(seats = 3)
        val (first, second) = play.state.unrevealed().map { it.id }
        val shown = play.state.score.revealed.size
        play.reveal(first)

        assertEquals(nothing, play.state.reveal(second, faceUp = shown))
        assertEquals(nothing, play.state.turnUp(second, faceUp = shown))
    }

    @Test
    fun `the game is not ended for a seat that is no longer the one the screen offered`() {
        val play = game(seats = 3) { points(ANNA, 10) }
        val shown = play.state.winnerChoices()
        play.act { adjustPoints(ANNA, -1) }

        assertEquals(nothing, play.state.endGame(ANNA, shown))
        assertEquals(1, play.state.endGame(ANNA, play.state.winnerChoices()).size)
    }

    @Test
    fun `the game is not stopped over standings the screen had not seen`() {
        val play = game(seats = 3) { points(ANNA, 8) }
        val shown = play.state.standings()
        play.points(BEN, 9)

        assertEquals(nothing, play.state.stopGame(ANNA, shown))
        assertEquals(1, play.state.stopGame(ANNA).size)
    }

    @Test
    fun `an outcome is not recorded over votes the screen had not seen`() {
        val play = game(seats = 3) {
            agendaPhase()
            openAgenda("First")
        }
        val shown = play.state.agenda.open?.votes
        play.vote(Choice.Against, 3, BEN)

        assertEquals(nothing, play.state.resolveAgenda(Choice.For, votes = shown))
    }
}
