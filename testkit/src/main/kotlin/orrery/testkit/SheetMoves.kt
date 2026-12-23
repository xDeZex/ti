package orrery.testkit

import kotlin.random.Random
import kotlin.random.nextInt
import orrery.catalog.PlanetId
import orrery.catalog.RelicId
import orrery.catalog.TechId
import orrery.game.SeatId
import orrery.game.event.CounterSet
import orrery.game.event.LeaderSet
import orrery.game.event.NoteSet
import orrery.game.event.PlanetExhaustedSet
import orrery.game.event.PlanetGained
import orrery.game.event.PlanetLost
import orrery.game.event.RelicGained
import orrery.game.event.RelicLost
import orrery.game.event.TechGained
import orrery.game.event.TechLost
import orrery.game.log.GameState
import orrery.game.sheet.Counter
import orrery.game.sheet.LeaderStatus
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.gainRelic
import orrery.game.sheet.gainTech
import orrery.game.sheet.leadersOf
import orrery.game.sheet.losePlanet
import orrery.game.sheet.loseRelic
import orrery.game.sheet.planetsOf
import orrery.game.sheet.relicsOf
import orrery.game.sheet.researchOptions
import orrery.game.sheet.setLeader
import orrery.game.sheet.setNote
import orrery.game.sheet.setPlanetExhausted

internal val sheetMoves = Moves(
    sensible = listOf(
        { random -> adjustCounter(anySeat(random), Counter.entries.random(random), random.nextInt(-3..5)) },
        { random ->
            val seat = anySeat(random)
            researchOptions(seat).randomOrNull(random)?.let { gainTech(seat, it.tech.id) }.orEmpty()
        },
        { random -> gainPlanet(anySeat(random), anyPlanet(random)) },
        { random ->
            val seat = anySeat(random)
            planetsOf(seat).randomOrNull(random)?.let { losePlanet(seat, it.planet.id) }.orEmpty()
        },
        { random ->
            val seat = anySeat(random)
            planetsOf(seat).randomOrNull(random)?.let {
                setPlanetExhausted(seat, it.planet.id, !it.exhausted)
            }.orEmpty()
        },
        { random ->
            val seat = anySeat(random)
            leadersOf(seat).randomOrNull(random)?.let { setLeader(seat, it.leader.id, it.next) }.orEmpty()
        },
        { random -> setup.ruleset.relics().randomOrNull(random)?.let { gainRelic(anySeat(random), it.id) }.orEmpty() },
        { random ->
            val seat = anySeat(random)
            relicsOf(seat).randomOrNull(random)?.let { loseRelic(seat, it) }.orEmpty()
        },
        { random -> setNote(anySeat(random), listOf("", "owes 2", "deal").random(random)) },
    ),
    senseless = listOf(
        { random -> listOf(CounterSet(strangeSeat(random), Counter.entries.random(random), random.nextInt(-5..40))) },
        { random -> listOf(TechGained(strangeSeat(random), anyTech(random))) },
        { random -> listOf(TechLost(strangeSeat(random), anyTech(random))) },
        { random -> listOf(PlanetGained(strangeSeat(random), anyPlanet(random))) },
        { random -> listOf(PlanetLost(strangeSeat(random), anyPlanet(random))) },
        { random -> listOf(PlanetExhaustedSet(strangeSeat(random), anyPlanet(random), random.nextBoolean())) },
        { random -> listOf(LeaderSet(strangeSeat(random), "nobody", LeaderStatus.entries.random(random))) },
        { random -> listOf(RelicGained(strangeSeat(random), RelicId("shard"))) },
        { random -> listOf(RelicLost(strangeSeat(random), RelicId("nothing"))) },
        { random -> listOf(NoteSet(strangeSeat(random), "x")) },
    ),
)

private fun GameState.anyPlanet(random: Random): PlanetId = setup.ruleset.planets().random(random).id
private fun anyTech(random: Random) = TechId(listOf("st", "nope").random(random))

fun Script.counter(seat: SeatId, counter: Counter, change: Int) = act { adjustCounter(seat, counter, change) }

fun Script.tech(seat: SeatId, id: String) = act { gainTech(seat, TechId(id)) }
