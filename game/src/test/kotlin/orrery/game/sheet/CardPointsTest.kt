package orrery.game.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.game.SeatId
import orrery.game.event.PlanetGained
import orrery.game.event.RelicGained
import orrery.game.log.Act
import orrery.game.log.advise
import orrery.game.log.summary
import orrery.game.score.ledger
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CLEO
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.scores
import orrery.testkit.styx

private val SHARD = RelicId("shard")
private val STYX = PlanetId("styx")
private val BOXES = BASE_GAME.copy(pok = true, thundersEdge = true)

/** A card on a seat's sheet that is worth a point while held brings the point, in the same act. */
class CardPointsTest {
    private fun play(script: Script.() -> Unit = {}) = game(seats = 3, ruleset = BOXES, play = script)

    private val cards: List<Pair<Script.(SeatId) -> Unit, Script.(SeatId) -> Unit>> = listOf(
        Pair({ seat -> act { gainRelic(seat, SHARD) } }, { seat -> act { loseRelic(seat, SHARD) } }),
        Pair({ seat -> act { gainPlanet(seat, STYX) } }, { seat -> act { losePlanet(seat, STYX) } }),
    )

    @Test
    fun `the card brings its point, moves it and takes it away`() = cards.forEach { (gain, lose) ->
        val play = play()
        play.gain(ANNA)
        assertEquals(listOf(1, 0, 0), play.scores())

        play.gain(BEN)
        assertEquals(listOf(0, 1, 0), play.scores())
        assertEquals(1, play.state.score.grants.size)
        play.undo()
        assertEquals(listOf(1, 0, 0), play.scores())
        play.redo()

        play.lose(BEN)
        assertEquals(listOf(0, 0, 0), play.scores())
        assertEquals(emptyList(), play.state.score.grants)
    }

    @Test
    fun `a point the seat already holds is not doubled`() {
        val relic = play {
            addPoints(BEN, "shard")
            act { gainRelic(BEN, SHARD) }
        }
        assertEquals(listOf(0, 1, 0), relic.scores())

        val planet = play {
            styx(BEN)
            act { gainPlanet(BEN, STYX) }
        }
        assertEquals(listOf(0, 1, 0), planet.scores())
    }

    @Test
    fun `a point given without the card moves to whoever adds the card`() {
        val play = play {
            styx(ANNA)
            act { gainPlanet(BEN, STYX) }
        }
        assertEquals(listOf(0, 1, 0), play.scores())
    }

    @Test
    fun `moving the point on Score moves the card that is with it, in one act`() {
        val play = play {
            act { gainRelic(ANNA, SHARD) }
            act { gainPlanet(ANNA, STYX) }
        }
        play.state.ledger(ANNA).forEach { play.transfer(it.id, BEN) }
        assertEquals(listOf(0, 2, 0), play.scores())
        assertEquals(BEN, play.state.relicHolder(SHARD))
        assertEquals(BEN, play.state.holderOf(STYX))
        play.undo(2)
        assertEquals(listOf(2, 0, 0), play.scores())
        assertEquals(ANNA, play.state.relicHolder(SHARD))
        assertEquals(ANNA, play.state.holderOf(STYX))
    }

    @Test
    fun `a card that is with somebody else, or nobody, stays where it is when the point moves`() {
        val play = play {
            act { listOf(RelicGained(CLEO, SHARD)) }
            addPoints(ANNA, "shard")
            addPoints(ANNA, "styx")
        }
        play.state.ledger(ANNA).forEach { play.transfer(it.id, BEN) }
        assertEquals(listOf(0, 2, 0), play.scores())
        assertEquals(CLEO, play.state.relicHolder(SHARD))
        assertEquals(null, play.state.holderOf(STYX))
    }

    @Test
    fun `losing the card leaves a point another seat holds`() {
        val play = play {
            act { gainPlanet(BEN, STYX) }
            styx(CLEO)
            act { losePlanet(BEN, STYX) }
        }
        assertEquals(listOf(0, 0, 1), play.scores())
    }

    @Test
    fun `a card on a sheet from before has no point until it moves`() {
        val play = play {
            act { listOf(RelicGained(BEN, SHARD), PlanetGained(BEN, STYX)) }
        }
        assertEquals(listOf(0, 0, 0), play.scores())
        play.act { loseRelic(BEN, SHARD) }
        play.act { gainPlanet(CLEO, STYX) }
        assertEquals(listOf(0, 0, 1), play.scores())
    }

    @Test
    fun `a relic that only sometimes scores brings no point`() {
        val play = play {
            listOf("emphidia", "bookoflatvinia", "thesilverflame", "neuraloop").forEach { id ->
                act { gainRelic(BEN, RelicId(id)) }
            }
        }
        assertEquals(emptyList(), play.state.score.grants)
    }

    @Test
    fun `the act says both the card and the point, without advice`() {
        val play = play { act { gainRelic(ANNA, SHARD) } }
        val events = play.state.gainRelic(BEN, SHARD)
        assertEquals(emptyList(), advise(play.state, events))
        assertEquals(
            "Ben gained Shard of the Throne, Anna −1 Shard of the Throne (relic), " +
                "Ben +1 Shard of the Throne (relic)",
            summary(play.state, Act(0, events)),
        )
    }
}
