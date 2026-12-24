package orrery.game.agenda

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.GrantId
import orrery.game.SeatId
import orrery.game.event.VpGranted
import orrery.game.event.VpRevoked
import orrery.game.log.Act
import orrery.game.log.advise
import orrery.game.log.setEliminated
import orrery.game.log.summary
import orrery.game.score.ledger
import orrery.game.score.transferPoint
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.removeLaw
import orrery.testkit.resolve
import orrery.testkit.scores

/** A law that names who holds its card goes with its point. */
class LawHolderTest {
    private fun Script.elect(card: String, seat: SeatId) {
        openCard(card)
        resolve(Choice.Player(seat))
    }

    private fun Script.pointOf(seat: SeatId): GrantId = state.ledger(seat).last().id

    private fun Script.holders() = state.laws().map { (it.elected as? Choice.Player)?.seat }

    @Test
    fun `moving the point of a law moves its holder, and one undo takes both back`() {
        for (card in listOf("shard_of_the_throne", "crown_of_emphidia", "censure")) {
            val play = game(seats = 3, ruleset = BASE_GAME.copy(pok = card == "censure")) { elect(card, BEN) }
            val before = play.state
            play.transfer(play.pointOf(BEN), CLEO)

            assertEquals(listOf(0, 0, 1), play.scores(), card)
            assertEquals(listOf<SeatId?>(CLEO), play.holders(), card)
            assertEquals(before.laws().single().card, play.state.laws().single().card)

            play.undo()
            assertEquals(listOf(0, 1, 0), play.scores(), card)
            assertEquals(before.laws(), play.state.laws(), card)
        }
    }

    @Test
    fun `it was passed in the round of its vote, however late it moves`() {
        val play = game(seats = 3) {
            elect("shard_of_the_throne", BEN)
            everyonePasses()
            nextRound()
        }
        assertEquals(1, play.state.passedIn(play.state.laws().single()))
        play.transfer(play.pointOf(BEN), CLEO)
        assertEquals(1, play.state.passedIn(play.state.laws().single()))
    }

    @Test
    fun `the act says who has the card now, and asks nothing`() {
        val play = game(seats = 3) { elect("shard_of_the_throne", BEN) }
        val events = play.state.transferPoint(play.pointOf(BEN), CLEO)
        assertEquals(emptyList(), advise(play.state, events))
        assertEquals(
            "Ben −1 Shard of the Throne (agenda), Cleo +1 Shard of the Throne (agenda), " +
                "Shard of the Throne now with Cleo",
            summary(play.state, Act(0, events)),
        )
    }

    @Test
    fun `a point kept from a law that is gone moves alone`() {
        val play = game(seats = 3) {
            elect("shard_of_the_throne", BEN)
            removeLaw(LawId(1))
            elect("shard_of_the_throne", CLEO)
        }
        play.transfer(play.pointOf(BEN), ANNA)
        assertEquals(listOf(1, 0, 1), play.scores())
        assertEquals(listOf<SeatId?>(CLEO), play.holders())
    }

    @Test
    fun `the point of an elected planet moves and the law stays with the planet`() {
        val play = game(seats = 3) {
            openCard("holy_planet_of_ixth")
            resolve(Choice.Named("Bereg"), pointTo = BEN)
        }
        val laws = play.state.laws()
        play.transfer(play.pointOf(BEN), CLEO)
        assertEquals(listOf(0, 0, 1), play.scores())
        assertEquals(laws, play.state.laws())
    }

    /** As every version up to v207 wrote it: the point alone. */
    private fun movedByAnOlderVersion() = game(seats = 3) {
        elect("shard_of_the_throne", BEN)
        act { listOf(VpRevoked(GrantId(1)), VpGranted(GrantId(2), CLEO, score.grants.single().source, 1, true)) }
    }

    @Test
    fun `a log in which the point moved alone shows what it showed`() {
        val play = movedByAnOlderVersion()
        assertEquals(listOf(0, 0, 1), play.scores())
        assertEquals(listOf<SeatId?>(BEN), play.holders())
        assertEquals(listOf(LawId(1)), play.state.laws().map { it.id })
    }

    @Test
    fun `where they had come apart, the next move of the point brings the law along`() {
        val play = movedByAnOlderVersion()
        play.transfer(play.pointOf(CLEO), ANNA)
        assertEquals(listOf(1, 0, 0), play.scores())
        assertEquals(listOf<SeatId?>(ANNA), play.holders())
    }

    @Test
    fun `the law that moved is discarded with its new holder and not with its old one`() {
        val play = game(seats = 3) { elect("shard_of_the_throne", BEN) }
        play.transfer(play.pointOf(BEN), CLEO)
        play.act { setEliminated(BEN, true) }
        assertEquals(1, play.state.laws().size)
        play.act { setEliminated(CLEO, true) }
        assertEquals(emptyList(), play.state.laws())
    }

    @Test
    fun `where the law names the player its point comes back to, the point moves alone`() {
        val state = movedByAnOlderVersion().state
        val events = state.transferPoint(state.ledger(CLEO).last().id, BEN)
        assertEquals(
            "Cleo −1 Shard of the Throne (agenda), Ben +1 Shard of the Throne (agenda)",
            summary(state, Act(0, events)),
        )
    }

    @Test
    fun `a law that passes beside another of its name is told as passed`() {
        val play = game(seats = 3) {
            openAgenda("", AgendaType.Law, AgendaOutcome.ForAgainst)
            resolve(Choice.For)
            openAgenda("", AgendaType.Law, AgendaOutcome.ElectPlayer)
        }
        val events = play.state.resolveAgenda(Choice.Player(BEN))
        assertEquals("Ben elected, Law passed: Unnamed law", summary(play.state, Act(0, events)))
    }
}
