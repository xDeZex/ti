package orrery.combat

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import orrery.catalog.Catalog
import orrery.catalog.CombatModifierId
import orrery.catalog.FactionId
import orrery.catalog.UnitType

val catalog = Catalog.load()

fun party(vararg units: Pair<UnitType, Int>) = Party(counts = units.toMap())

fun Party.of(faction: String) = copy(faction = FactionId(faction))

fun Party.using(vararg modifiers: String) = copy(modifiers = modifiers.map(::CombatModifierId).toSet())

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
    is FightStep.Choose -> perform(FightCommand.Choose(round, due.side, suggestedChoice(), plays.size))
    is FightStep.Settle, is FightStep.Window, null -> error("nothing is waited for")
}

/** To the next round or the end. */
fun Fight.playOneRound(): Fight = generateSequence(next()) { it.next() }.first { it.ending != null || it.round > round }

fun Fight.playOut(): Fight = generateSequence(this) { it.next() }.first { it.ending != null }

/** Plays [matchup] many times and compares how it ends with the odds. */
fun assertAgrees(name: String, matchup: Matchup, trials: Int = 6000) {
    val endings = (1L..trials).map { seed -> checkNotNull(matchup.fight(catalog, seed)).playOut().ending }
        .groupingBy { it }.eachCount()
    fun share(ending: Ending) = (endings[ending] ?: 0).toDouble() / trials
    val win = share(Ending.Won(Side.Attacker))
    val draw = share(Ending.BothGone)
    val lose = share(Ending.Won(Side.Defender))
    val odds = checkNotNull(matchup.odds(catalog))
    val measured = "$name: played $win $draw $lose, odds ${odds.win} ${odds.draw} ${odds.lose}"
    println(measured)
    assertTrue(odds.exact, name)
    assertEquals(odds.win, win, 0.025, measured)
    assertEquals(odds.draw, draw, 0.025, measured)
    assertEquals(odds.lose, lose, 0.025, measured)
}
