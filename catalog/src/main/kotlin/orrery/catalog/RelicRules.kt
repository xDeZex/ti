package orrery.catalog

private val OBSIDIAN = RelicId("obsidian")

/** How many secrets a seat holding [relics] may have: The Obsidian adds one. */
fun Ruleset.secretCap(relics: Collection<RelicId>): Int = limits().secretCap + if (OBSIDIAN in relics) 1 else 0
