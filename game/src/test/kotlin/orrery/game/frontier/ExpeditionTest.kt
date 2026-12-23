package orrery.game.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import orrery.catalog.ExpeditionSliceId
import orrery.catalog.FactionId
import orrery.game.SeatId
import orrery.game.event.SliceClaimed
import orrery.game.log.advise
import orrery.game.log.fold
import orrery.game.log.summary
import orrery.game.round.giveSpeaker
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.breakthrough
import orrery.testkit.claim
import orrery.testkit.fractureOpen
import orrery.testkit.game
import orrery.testkit.rollFracture

class ExpeditionTest {
    private fun edge(play: Script.() -> Unit = {}) = game(seats = 3, ruleset = EDGE_GAME, play = play)

    /** Ben plays the Cabal. */
    private fun cabal(play: Script.() -> Unit): Script {
        val seats = defaultSeats(3).map { if (it.id == BEN) it.copy(faction = FactionId("cabal")) else it }
        return Script(createGame(seats, EDGE_GAME)).apply(play)
    }

    private fun Script.claimants() = state.expedition().map { it.claimant?.name }

    private fun Script.advice(seat: SeatId, slice: String) = state.let {
        advise(it, it.setup.ruleset, it.claimSlice(seat, ExpeditionSliceId(slice))).map { advice -> advice.code }
    }

    @Test
    fun `six slices start free, and a claim is undone and redone`() {
        val play = edge()
        assertEquals(List(6) { null }, play.claimants())

        play.claim(BEN, "influence")
        assertEquals(listOf(null, "Ben", null, null, null, null), play.claimants())
        play.undo()
        assertEquals(List(6) { null }, play.claimants())
        play.redo()
        assertEquals(BEN, play.state.claimant(ExpeditionSliceId("influence")))
    }

    @Test
    fun `any seat claims, also several over the game, until all six are taken`() {
        val play = edge {
            listOf("resources", "influence", "trade_goods", "action_cards", "secret_objective", "tech_specialty")
                .forEachIndexed { index, slice ->
                    claim(SeatId(index % 3), slice)
                    endTurn()
                }
        }
        assertEquals(listOf<String?>("Anna", "Ben", "Cleo", "Anna", "Ben", "Cleo"), play.claimants())
    }

    @Test
    fun `a slice has one claimant, and a repeated tap leaves no act`() {
        val play = edge { claim(ANNA, "resources") }
        assertEquals(listOf("expedition.claimed"), play.advice(BEN, "resources"))

        val acts = play.log.liveActs.size
        play.claim(ANNA, "resources")
        assertEquals(acts, play.log.liveActs.size)

        play.claim(BEN, "resources")
        assertEquals("Ben", play.claimants().first())
    }

    @Test
    fun `one slice a turn, whether it is claimed before or after End turn is tapped`() {
        val play = edge()
        assertEquals(emptyList(), play.advice(ANNA, "resources"))
        play.claim(ANNA, "resources")
        assertEquals(listOf("expedition.secondClaim"), play.advice(ANNA, "influence"))
        assertEquals(emptyList(), play.advice(BEN, "influence"))
        play.endTurn()
        assertEquals(listOf("expedition.secondClaim"), play.advice(ANNA, "influence"))
    }

    @Test
    fun `the next turn may claim again, in the same round and in the next`() {
        val play = edge {
            endTurn()
            claim(ANNA, "resources")
            endTurn()
            endTurn()
        }
        assertEquals(emptyList(), play.advice(ANNA, "influence"))
        play.claim(ANNA, "influence")
        play.everyonePasses()
        play.nextRound()
        play.startActionPhase()
        assertEquals(emptyList(), play.advice(ANNA, "trade_goods"))
    }

    @Test
    fun `the last one to pass still claims for that turn`() {
        val play = edge {
            everyonePasses()
            claim(CLEO, "resources")
        }
        assertEquals(listOf("expedition.secondClaim"), play.advice(CLEO, "influence"))
    }

    @Test
    fun `the only seat left claims once for the turn it ended and again for the one it is in`() {
        val play = edge {
            endTurn()
            pass()
            pass()
            endTurn()
            claim(ANNA, "resources")
        }
        assertEquals(emptyList(), play.advice(ANNA, "influence"))
        play.claim(ANNA, "influence")
        play.endTurn()
        play.endTurn()
        assertEquals(emptyList(), play.advice(ANNA, "trade_goods"))
    }

    @Test
    fun `the only seat left claims twice around one End turn`() {
        val play = edge {
            endTurn()
            pass()
            pass()
            claim(ANNA, "resources")
            endTurn()
        }
        assertEquals(listOf("expedition.secondClaim"), play.advice(ANNA, "influence"))
    }

    @Test
    fun `a late correction keeps the turn of the claim it corrects`() {
        val play = edge {
            endTurn()
            claim(CLEO, "resources") // meant for Anna
            endTurn()
            endTurn()
            claim(ANNA, "resources")
        }
        assertEquals(emptyList(), play.advice(ANNA, "influence"))
    }

    @Test
    fun `a claim after the round has turned is not one of the new round's first turn`() {
        val play = edge {
            everyonePasses()
            finishStatus()
            claim(CLEO, "resources")
            act { giveSpeaker(CLEO) }
            startActionPhase()
        }
        assertEquals(emptyList(), play.advice(CLEO, "influence"))
    }

    @Test
    fun `without the box there is no board, and a claim is advised against but kept`() {
        val play = game(seats = 3)
        assertEquals(emptyList(), play.state.expedition())
        assertEquals(listOf("frontier.notInGame"), play.advice(ANNA, "resources"))
        play.claim(ANNA, "resources")
        assertEquals(ANNA, play.state.claimant(ExpeditionSliceId("resources")))
    }

    @Test
    fun `a claim that makes no sense changes nothing`() {
        val play = edge {
            act { listOf(SliceClaimed(SeatId(7), ExpeditionSliceId("resources"))) }
            act { listOf(SliceClaimed(ANNA, ExpeditionSliceId("nowhere"))) }
        }
        assertEquals(FrontierState(), play.state.frontier)
    }

    @Test
    fun `the Cabal's breakthrough opens the Fracture without a roll`() {
        val play = cabal { claim(BEN, "resources") }
        assertEquals(true, play.state.isFractureOpen())
        assertNull(play.state.fractureRoller())
        play.undo()
        assertEquals(false, play.state.isFractureOpen())
    }

    @Test
    fun `a corrected claim takes back the breakthrough and the roll it brought`() {
        val play = edge { claim(ANNA, "resources") }
        play.claim(BEN, "resources")
        assertEquals(listOf(false, true), listOf(ANNA, BEN).map(play.state::hasBreakthrough))
        assertEquals(listOf(BEN), play.state.frontier.rollsOwed)
    }

    @Test
    fun `a seat with another claim keeps its breakthrough`() {
        val play = edge {
            claim(ANNA, "resources")
            claim(ANNA, "influence")
            claim(BEN, "resources")
        }
        assertEquals(true, play.state.hasBreakthrough(ANNA))
    }

    @Test
    fun `a corrected claim closes the Fracture the Cabal opened by it`() {
        val play = cabal { claim(BEN, "resources") }
        play.claim(ANNA, "resources")
        assertEquals(false, play.state.isFractureOpen())
        assertEquals(ANNA, play.state.fractureRoller())
    }

    @Test
    fun `a corrected claim leaves a breakthrough that was there before it`() {
        val play = edge {
            breakthrough(ANNA)
            claim(ANNA, "resources")
            claim(BEN, "resources")
        }
        assertEquals(listOf(true, true), listOf(ANNA, BEN).map(play.state::hasBreakthrough))
    }

    @Test
    fun `slices corrected one after the other take the breakthrough back with the last`() {
        val play = edge {
            claim(ANNA, "resources")
            claim(ANNA, "influence")
            claim(BEN, "resources")
            claim(BEN, "influence")
        }
        assertEquals(false, play.state.hasBreakthrough(ANNA))
    }

    @Test
    fun `a corrected Cabal claim leaves a Fracture that was opened by hand`() {
        val play = cabal {
            fractureOpen(true)
            claim(BEN, "resources")
            claim(ANNA, "resources")
        }
        assertEquals(false, play.state.hasBreakthrough(BEN))
        assertEquals(true, play.state.isFractureOpen())
    }

    @Test
    fun `a corrected Cabal claim closes the Fracture it reopened, whatever was rolled before`() {
        val play = cabal {
            breakthrough(ANNA)
            rollFracture(10)
            fractureOpen(false)
            claim(BEN, "resources")
        }
        assertEquals(true, play.state.isFractureOpen())
        play.claim(ANNA, "resources")
        assertEquals(false, play.state.isFractureOpen())
    }

    @Test
    fun `the act says who claimed what`() {
        val acts = edge { claim(BEN, "trade_goods") }.log.liveActs
        assertEquals(
            "Ben claimed the Trade goods slice, Ben gained a breakthrough",
            summary(fold(CATALOG, acts.dropLast(1)), acts.last()),
        )
    }
}
