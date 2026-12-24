package orrery.catalog

/** The cards that change what a player does in the status phase, and by how much. */
object StatusRules {
    /** What a player draws where no card says otherwise. */
    const val DRAWS = 1

    /** Draws [NEURAL_MOTIVATOR_DRAWS] instead of [DRAWS]. */
    val neuralMotivator = TechId("nm")
    const val NEURAL_MOTIVATOR_DRAWS = 2

    /** Gains [HYPER_METABOLISM_TOKENS] tokens instead of the usual two. */
    val hyperMetabolism = TechId("hm")
    const val HYPER_METABOLISM_TOKENS = 3

    /** Faction ability: tokens gained on top of the others. */
    const val VERSATILE = "versatile"
    const val VERSATILE_TOKENS = 1

    /** Faction ability: every draw takes this many more, and as many are then discarded. */
    const val SCHEMING = "scheming"
    const val SCHEMING_CARDS = 1

    /** Faction ability: no card limits the hand. */
    const val CRAFTY = "crafty"

    /** Faction ability: infantry placed as the phase starts. */
    const val MITOSIS = "mitosis"
    const val MITOSIS_INFANTRY = 1

    /** Law: its owner draws as the phase ends. */
    val ministerOfPolicy = AgendaId("minister_policy")
    const val MINISTER_DRAWS = 1

    /** Law, when For won: the most action cards a hand holds. */
    val executiveSanctions = AgendaId("sanctions")
    const val SANCTIONS_HAND = 3

    /** Law, when For won: the most command tokens a fleet pool holds. */
    val fleetRegulations = AgendaId("regulations")
    const val REGULATIONS_FLEET = 4

    /** Breakthrough: its owner and each player coexisting with them draw this many more, for each such pair. */
    val slumberstate = BreakthroughId("titansbt")
    const val SLUMBERSTATE_CARDS = 1
}
