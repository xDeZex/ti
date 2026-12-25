package orrery.catalog

import kotlinx.serialization.Serializable

/** The victory points a game is played to unless the players choose otherwise. */
const val DEFAULT_VP_TARGET = 10

/** What the players agreed on before the game. It is part of the log. */
@Serializable
data class RulesetConfig(
    val pok: Boolean,
    val thundersEdge: Boolean,
    val vpTarget: Int,
    val galacticEvents: Set<GalacticEventId>,
)

/** What one seat may score and hold. [publicsPerStatus] is null when there is no limit. */
data class Limits(val publicsPerStatus: Int?, val secretsPerStatus: Int, val secretCap: Int)

/** When a game ends, and who then wins it. */
sealed interface GameEnd {
    /** At once when a seat reaches the target, and that seat wins. */
    data object FirstAtTarget : GameEnd

    /** After the status phase by whose end a seat has reached the target: most points win, then [tieBreak]. */
    data class MostPointsAfterStatus(val tieBreak: GalacticEvent.TieBreak?) : GameEnd
}

/** How many command tokens stand in each of a seat's three pools. */
data class CommandPools(val tactic: Int, val fleet: Int, val strategy: Int)

/**
 * The one place that knows what the boxes change. Two rulesets with the same [config] are equal.
 *
 * A game uses the newest printing its boxes bring. Codex content is free and always in, except the
 * Council Keleres line of Codex III, which needs one of the two expansions.
 *
 * The lists hold what a game may use. The lookups by id look through every box and printing, for the name and values of
 * something the table recorded all the same; they are null only for an id the catalog does not have.
 */
class Ruleset(val config: RulesetConfig, private val catalog: Catalog) {
    val hasLeaders: Boolean get() = config.pok
    val hasMechs: Boolean get() = config.pok
    val hasBreakthroughs: Boolean get() = config.thundersEdge
    val hasExpedition: Boolean get() = config.thundersEdge

    /** Rapid Mobilization: everyone begins with their breakthrough, and the Fracture is already in play. */
    val startsMobilized: Boolean get() = inPlay("mobilization")

    /** Advent of the War Sun and Age of Fighters: what everyone has before the first turn. */
    val startsWithWarSuns: Boolean get() = inPlay("advent_war_sun")
    val startsWithFighterUpgrade: Boolean get() = inPlay("age_fighters")

    /** Cultural Exchange deals the leaders round; these factions sit it out and keep their commander locked. */
    fun startsWithCommander(faction: FactionId): Boolean =
        inPlay("cultural_exchange") && faction !in setOf(FactionId("firmament"), FactionId("obsidian"))

    private fun inPlay(event: String): Boolean = galacticEventsInPlay().any { it.id == GalacticEventId(event) }

    /** What the die for the Fracture can show, and which of it brings the Fracture into play. */
    val fractureDie: IntRange = 1..10
    val fractureOpensOn: Set<Int> = setOf(1, 10)

    /** The point for holding Styx, the legendary planet of the Fracture. */
    val styx: VpSourceId = VpSourceId("styx")

    /** The points for the custodians token and for the primary of Imperial. */
    val custodians: VpSourceId = VpSourceId("custodians")
    val imperial: VpSourceId = VpSourceId("imperial")

    /** The faction whose own token gives it initiative 0. */
    val zeroTokenFaction: FactionId = FactionId("naalu")

    /** The pools a seat begins the game with. */
    val startingCommandTokens: CommandPools get() = CommandPools(tactic = 3, fleet = 3, strategy = 2)

    /** How many command tokens each player has in the box, the pools and the board together. */
    val commandTokenLimit: Int get() = 16

    fun with(config: RulesetConfig): Ruleset = Ruleset(config, catalog)

    /** Whether a seat may hold any number of commodities. */
    val commoditiesUnlimited: Boolean
        get() = galacticEventsInPlay().any {
            it.effect?.commodityLimit == GalacticEvent.CommodityLimit.Unlimited
        }

    fun has(box: Box): Boolean = when (box) {
        Box.Base, Box.Codex1, Box.Codex2, Box.Codex4 -> true
        Box.ProphecyOfKings -> config.pok
        Box.ThundersEdge -> config.thundersEdge
        Box.Codex3 -> config.pok || config.thundersEdge
    }

    /** 7 and 8 seats need Prophecy of Kings. */
    fun maxSeats(): Int = if (config.pok) 8 else 6

    fun picksPerSeat(seats: Int): Int {
        require(seats in 3..8) { "a game seats 3 to 8, not $seats" }
        return if (seats <= 4) 2 else 1
    }

    /** The eight cards in initiative order. */
    fun strategyCards(): List<StrategyCard> {
        val byId = catalog.strategyCards.associateBy { it.id }
        return catalog.strategyCards
            .filter { inPrint(it.current, it.box, it.supersededBy?.let { next -> byId[next]?.box }) }
            .sortedBy { it.initiative }
    }

    /**
     * The factions a seat can choose while others hold [taken]: not one of those, not a second Keleres,
     * and not a Keleres together with the faction whose home it borrows.
     */
    fun factions(taken: Set<FactionId> = emptySet()): List<Faction> {
        val held = catalog.factions.filter { it.id in taken }
        val borrowed = held.mapNotNull { it.excludesFaction }.toSet()
        val variants = held.mapNotNull { it.variantOf }.toSet()
        return factionsInBoxes().filter {
            it.selectable &&
                it.id !in taken &&
                it.id !in borrowed &&
                it.variantOf !in variants &&
                it.excludesFaction !in taken
        }
    }

    fun technologies(): List<Technology> {
        val factions = factionIds()
        val byId = catalog.technologies.associateBy { it.id }
        return catalog.technologies.filter {
            inPrint(it.current, it.box, it.supersededBy?.let { next -> byId[next]?.box }) &&
                inGame(it.factionId, factions)
        }
    }

    fun units(): List<UnitProfile> {
        val factions = factionIds()
        val byId = catalog.units.associateBy { it.id }
        return catalog.units.filter {
            inPrint(it.current, it.box, it.supersededBy?.let { next -> byId[next]?.box }) &&
                inGame(it.factionId, factions) &&
                (hasMechs || it.type != UnitType.Mech)
        }
    }

    fun objectives(): List<Objective> = catalog.objectives.filter { has(it.box) }

    /** The planets a seat can take and an agenda can elect. */
    fun planets(): List<Planet> {
        val boxed = catalog.planets.filter { has(it.box) && it.faceOf == null && !it.scenarioOnly }
        // Thunder's Edge brings a new tile for a planet the base game already has.
        val reprinted = boxed.filter { it.box == Box.ThundersEdge }.map { it.name }.toSet()
        return boxed.filter { it.box == Box.ThundersEdge || it.name !in reprinted }.map(::asPrinted)
    }

    /** [planets] and the other sides of their cards, which lie on the table with them. */
    fun planetFaces(): List<Planet> {
        val cards = planets()
        val ids = cards.map { it.id }.toSet()
        return cards + catalog.planets.filter { it.faceOf in ids }
    }

    fun agendas(): List<Agenda> =
        catalog.agendas.filter { it.current && has(it.box) && !(config.pok && it.removedWithPok) }

    fun relics(): List<Relic> {
        // Relics come from exploration, which the base game alone does not have.
        if (!config.pok && !config.thundersEdge) return emptyList()
        return catalog.relics.filter { it.current && has(it.box) && (config.pok || !it.requiresPok) }
    }

    fun breakthroughs(): List<Breakthrough> {
        if (!hasBreakthroughs) return emptyList()
        val factions = factionIds()
        return catalog.breakthroughs.filter { it.factionId in factions }
    }

    /** The parts of the expedition to claim, in the order of the board. */
    fun expeditionSlices(): List<ExpeditionSlice> = catalog.expeditionSlices.filter { has(it.box) }

    /** The events that may be chosen for a game with these boxes. */
    fun galacticEvents(): List<GalacticEvent> = catalog.galacticEvents.filter {
        when {
            config.thundersEdge -> config.pok || it.withoutPok != GalacticEvent.WithoutPok.Removed

            // Codex IV published its events before Thunder's Edge; one that leans on Prophecy of Kings needs it.
            else -> it.firstPrinted == Box.Codex4 && (config.pok || it.withoutPok != GalacticEvent.WithoutPok.Partial)
        }
    }

    fun galacticEventsInPlay(): List<GalacticEvent> = galacticEvents().filter { it.id in config.galacticEvents }

    /** A source that hangs on an agenda, a relic or an event goes when that does. */
    fun vpSources(): List<VpSourceEntry> {
        val agendas = agendas().mapNotNull { it.vpSourceId }.toSet()
        val relics = relics().mapNotNull { it.vpSourceId }.toSet()
        val events = galacticEventsInPlay().mapNotNull { it.vpSourceId }.toSet()
        val behindAgenda = catalog.agendas.mapNotNull { it.vpSourceId }.toSet()
        val behindRelic = catalog.relics.mapNotNull { it.vpSourceId }.toSet()
        return catalog.vpSources.filter {
            has(it.box) &&
                (it.id !in behindAgenda || it.id in agendas) &&
                (it.id !in behindRelic || it.id in relics) &&
                (it.category != VpSourceEntry.Category.GalacticEvent || it.id in events)
        }
    }

    /** Effects of the factions and boxes in the game. A galactic event's only when it was chosen. */
    fun combatModifiers(): List<CombatModifier> {
        val factions = factionIds()
        val events = galacticEventsInPlay().map { it.id.value }.toSet()
        return catalog.combatModifiers.filter {
            val owner = it.owner
            // A printing that Thunder's Edge replaced has no successor among the modifiers.
            val successor = if (it.supersededBy == null) Box.ThundersEdge else null
            inPrint(it.current, it.box, successor) &&
                (owner !is ModifierOwner.OfFaction || owner.faction in factions) &&
                (owner != ModifierOwner.Keleres || has(Box.Codex3)) &&
                (it.kind != ModifierKind.GalacticEvent || it.id.value in events)
        }
    }

    fun limits(): Limits {
        val unlimited = galacticEventsInPlay().any {
            it.effect?.publicsPerStatusPhase == GalacticEvent.PublicsPerStatusPhase.Unlimited
        }
        return Limits(publicsPerStatus = if (unlimited) null else 1, secretsPerStatus = 1, secretCap = 3)
    }

    /** Whether every public objective lies open from the start, so that none is left to turn up during play. */
    val publicsOpenFromSetup: Boolean
        get() = galacticEventsInPlay().any {
            it.effect?.publicsRevealed == GalacticEvent.PublicsRevealed.AllAtSetup
        }

    /** How many public objectives of each of the two stages the deck holds. */
    val publicsPerStage: Int get() = 5

    /** The public objectives of the deck, both stages together. */
    val publicDeck: Int get() = 2 * publicsPerStage

    /**
     * The round whose status phase finds no card left in the deck, two of them having been up from setup. A card an
     * agenda adds, or a deck that lies open from setup, does not change it.
     */
    val roundDeckIsSpent: Int get() = publicDeck - 1

    /**
     * How many public objectives of the deck lie face up by the status phase of [round], before its own reveal: two from
     * setup and one for each round gone by. A card an agenda adds comes on top of these.
     */
    fun publicsDue(round: Int): Int = if (publicsOpenFromSetup) publicDeck else minOf(round + 1, publicDeck)

    fun gameEnd(): GameEnd {
        val effect = galacticEventsInPlay().mapNotNull { it.effect }.find {
            it.gameEnds == GalacticEvent.GameEnds.EndOfStatusPhaseWithTargetReached &&
                it.winner == GalacticEvent.Winner.MostVp
        }
        return if (effect == null) GameEnd.FirstAtTarget else GameEnd.MostPointsAfterStatus(effect.tieBreak)
    }

    fun strategyCard(id: StrategyCardId): StrategyCard? = catalog.strategyCards.find { it.id == id }

    fun faction(id: FactionId): Faction? = catalog.factions.find { it.id == id }

    fun technology(id: TechId): Technology? = catalog.technologies.find { it.id == id }

    fun unit(id: UnitId): UnitProfile? = catalog.units.find { it.id == id }

    fun objective(id: ObjectiveId): Objective? = catalog.objectives.find { it.id == id }

    fun planet(id: PlanetId): Planet? = catalog.planets.find { it.id == id }?.let(::asPrinted)

    fun agenda(id: AgendaId): Agenda? = catalog.agendas.find { it.id == id }

    fun relic(id: RelicId): Relic? = catalog.relics.find { it.id == id }

    fun breakthrough(id: BreakthroughId): Breakthrough? = catalog.breakthroughs.find { it.id == id }

    fun galacticEvent(id: GalacticEventId): GalacticEvent? = catalog.galacticEvents.find { it.id == id }

    fun expeditionSlice(id: ExpeditionSliceId): ExpeditionSlice? = catalog.expeditionSlices.find { it.id == id }

    fun vpSource(id: VpSourceId): VpSourceEntry? = catalog.vpSources.find { it.id == id }

    /** Whether there is only one such point: it can move, and it hangs on one card, a relic, planet or agenda. */
    fun isSinglePoint(id: VpSourceId): Boolean = vpSource(id)?.losable == true && (
        catalog.relics.any { it.vpSourceId == id } ||
            catalog.planets.any { it.vpSourceId == id } ||
            catalog.agendas.any { it.vpSourceId == id }
        )

    override fun equals(other: Any?): Boolean = other is Ruleset && other.config == config

    override fun hashCode(): Int = config.hashCode()

    override fun toString(): String = "Ruleset($config)"

    /** [planet] with the values of the printing these boxes have. */
    private fun asPrinted(planet: Planet): Planet = planet.reprint?.takeIf { has(it.box) }
        ?.let { planet.copy(resources = it.resources, influence = it.influence) } ?: planet

    /** Whether this printing is the one on the table. [successor] is the box of what replaced it. */
    private fun inPrint(current: Boolean, box: Box, successor: Box?): Boolean =
        has(box) && (current || (successor == Box.ThundersEdge && !config.thundersEdge))

    private fun factionsInBoxes(): List<Faction> {
        val boxed = catalog.factions.filter { has(it.box) }
        val ids = boxed.map { it.id }.toSet()
        return boxed.filter { it.excludesFaction == null || it.excludesFaction in ids }
    }

    /** Every id a component of the factions in the boxes can name as its owner. */
    private fun factionIds(): Set<FactionId> = factionsInBoxes().flatMap { listOf(it.id, it.componentOwner) }.toSet()

    private fun inGame(owner: FactionId?, factions: Set<FactionId>): Boolean = when (owner?.value) {
        null -> true

        // The neutral units are a Thunder's Edge piece; their box says so.
        "neutral" -> true

        else -> owner in factions
    }
}
