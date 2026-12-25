package orrery.catalog

private val TITANS = FactionId("titans")
private const val SCORES_TAKEN_SECRETS = "plotsplots"

/** Whether this is the one faction whose promissory note gives a planet every trait. */
fun Ruleset.noteGivesEveryTrait(faction: FactionId?): Boolean = faction == TITANS

/** Whether an ability of this faction lets it score the secrets others have scored. */
fun Ruleset.scoresTakenSecrets(faction: Faction?): Boolean =
    faction?.abilities.orEmpty().any { it.id == SCORES_TAKEN_SECRETS }
