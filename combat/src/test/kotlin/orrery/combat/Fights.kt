package orrery.combat

import kotlin.test.assertEquals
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
