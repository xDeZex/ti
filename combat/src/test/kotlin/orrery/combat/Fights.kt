package orrery.combat

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import orrery.catalog.Catalog
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType

val catalog = Catalog.load()

fun party(vararg units: Pair<UnitType, Int>) = Party(counts = units.toMap())

fun Party.of(faction: String) = copy(faction = FactionId(faction))

fun Party.using(vararg modifiers: String) = copy(modifiers = modifiers.map(::CombatModifierId).toSet())

fun Party.upgraded(vararg types: UnitType) = copy(upgraded = types.toSet())

fun space(attacker: Party, defender: Party, rounds: Int? = null) =
    checkNotNull(Matchup(Battlefield.Space, attacker, defender, rounds).odds(catalog))

fun ground(attacker: Party, defender: Party, rounds: Int? = null) =
    checkNotNull(Matchup(Battlefield.Ground, attacker, defender, rounds).odds(catalog))

fun Odds.assertOdds(win: Double, draw: Double, lose: Double, undecided: Double = 0.0, within: Double = 1e-9) {
    assertEquals(win, this.win, within, "win")
    assertEquals(draw, this.draw, within, "draw")
    assertEquals(lose, this.lose, within, "lose")
    assertEquals(undecided, this.undecided, within, "undecided")
}

fun fight(attacker: Party, defender: Party, seed: Long = 1): Fight =
    checkNotNull(Matchup(attacker = attacker, defender = defender).fight(catalog, seed))

/** A bonus this large makes every die hit, or none. */
fun Party.sure() = copy(bonus = 10)
fun Party.hopeless() = copy(bonus = -10)

fun Fight.ids(side: Side, type: UnitType) =
    squads(side).filter { it.card.type == type }.flatMap { it.ships }.map { it.id }

/** What is due, of the hits that wait for an answer. */
fun Fight.due() = steps.filterIsInstance<FightStep.TakeHits>()

fun Fight.arrival(side: Side, type: UnitType) = catalog.arrivals(this, side).single { it.type == type }

/** Plays it, and checks that a second tap does nothing and that command and state survive being saved. */
fun Fight.play(play: Play, by: Side = play.on.enemy): Fight {
    assertTrue(fits(play), "$play fits")
    val command = FightCommand.Play(moment, by, play)
    val after = perform(command)
    assertNotEquals(this, after)
    assertEquals(after, perform(Json.decodeFromString<FightCommand>(Json.encodeToString<FightCommand>(command))))
    assertEquals(after, after.perform(command), "a second tap")
    assertEquals(after, Json.decodeFromString(Json.encodeToString(after)))
    return after
}

/** With the last dice thrown showing these [faces], heaviest ship first. */
fun Fight.showing(vararg faces: Int): Fight {
    val last = salvos.last()
    assertEquals(faces.size, last.dice.size, "dice")
    val shown = last.dice.zip(faces.toList()) { die, face -> die.copy(face = face) }
    return copy(salvos = salvos.dropLast(1) + last.copy(dice = shown))
}

/** Does what is due as the odds would. */
fun Fight.next(): Fight = when (val due = step) {
    is FightStep.Roll -> roll()
    is FightStep.TakeHits -> take(suggestion())
    is FightStep.Choose -> perform(FightCommand.Choose(moment, due.side, due.effect, suggestedChoice()))
    is FightStep.Settle, is FightStep.Window, null -> error("nothing is waited for")
}

/** To the next round or the end. */
fun Fight.playOneRound(): Fight = generateSequence(next()) { it.next() }.first { it.step == null || it.round > round }

fun Fight.playOut(): Fight = generateSequence(this) { it.next() }.first { it.step == null }

/** Plays [matchup] many times and compares how it ends with the odds. */
fun assertAgrees(name: String, matchup: Matchup, trials: Int = 6000) {
    val endings = (1L..trials).map { seed -> checkNotNull(matchup.fight(catalog, seed)).playOut().ending }
        .groupingBy { it }.eachCount()
    fun share(ending: Ending) = (endings[ending] ?: 0).toDouble() / trials
    val win = share(Ending.Won(Side.Attacker)) + share(Ending.NoCombat(Side.Attacker))
    val draw = share(Ending.BothGone) + share(Ending.NoCombat(null))
    val lose = share(Ending.Won(Side.Defender)) + share(Ending.NoCombat(Side.Defender))
    val odds = checkNotNull(matchup.odds(catalog))
    val measured = "$name: played $win $draw $lose, odds ${odds.win} ${odds.draw} ${odds.lose}"
    println(measured)
    assertTrue(odds.exact, name)
    assertEquals(odds.win, win, 0.025, measured)
    assertEquals(odds.draw, draw, 0.025, measured)
    assertEquals(odds.lose, lose, 0.025, measured)
}
