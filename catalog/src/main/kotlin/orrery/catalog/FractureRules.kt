package orrery.catalog

private val CABAL = FactionId("cabal")

/** Whether this faction's breakthrough puts the Fracture into play itself, with no die. */
fun Ruleset.breakthroughOpensFracture(faction: FactionId?): Boolean = faction == CABAL
