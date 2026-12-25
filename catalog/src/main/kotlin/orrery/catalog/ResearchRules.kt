package orrery.catalog

private val MUAAT = FactionId("muaat")
private val WAR_SUN = TechId("ws")
private val FIGHTER_II = TechId("ff2")
private val PSYCHOARCHAEOLOGY = TechId("pa")
private val AI_DEVELOPMENT_ALGORITHM = TechId("aida")
private val INHERITANCE_SYSTEMS = TechId("is")
private const val INHERITANCE_RESOURCES = 2
private const val ANALYTICAL = "analytical"

/** Whether this faction can research at all. */
fun Ruleset.mayResearch(faction: FactionId?): Boolean = faction != NEKRO

/** Whether this faction comes by the technologies of other factions by copying them. */
fun Ruleset.copiesTechnologies(faction: FactionId?): Boolean = faction == NEKRO

/** The war sun technology a galactic event gives this faction at the start, if any. Muaat is compensated instead. */
fun Ruleset.startingWarSun(faction: FactionId?): TechId? = WAR_SUN.takeIf { startsWithWarSuns && faction != MUAAT }

/** Whether this is the fighter upgrade, everyone's or the one a faction has in its place. */
fun Ruleset.isFighterUpgrade(tech: Technology): Boolean = tech.id == FIGHTER_II || tech.unitUpgradeOf == FIGHTER_II

/** Whether who owns these has every specialty for good, with no planet to exhaust: Psychoarchaeology. */
fun Ruleset.keepsSpecialties(owned: Collection<TechId>): Boolean = PSYCHOARCHAEOLOGY in owned

/** How many prerequisites may be ignored for [tech]: Jol-Nar's Analytical, and AI Development Algorithm. */
fun Ruleset.skippedPrerequisites(faction: Faction?, owned: Collection<TechId>, tech: Technology): Int {
    val upgrade = tech.color == TechColor.UnitUpgrade
    val analytical = !upgrade && faction?.abilities.orEmpty().any { it.id == ANALYTICAL }
    val algorithm = upgrade && AI_DEVELOPMENT_ALGORITHM in owned
    return listOf(analytical, algorithm).count { it }
}

/** The resources for which Inheritance Systems ignores every prerequisite; null for who does not own it. */
fun Ruleset.inheritanceCost(owned: Collection<TechId>): Int? =
    INHERITANCE_RESOURCES.takeIf { INHERITANCE_SYSTEMS in owned }
