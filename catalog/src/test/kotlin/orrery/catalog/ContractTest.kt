package orrery.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What every data file promises to the code that reads it (PLAN section 5). */
class ContractTest {
    private val catalog = Catalog.load()

    private val files = listOf(
        "strategy-cards", "factions", "technologies", "units", "objectives", "planets", "systems", "vp-sources",
        "combat-modifiers", "agendas", "relics", "breakthroughs", "galactic-events", "map-layouts",
        "expedition",
    ).associateWith { name ->
        val stream = checkNotNull(javaClass.getResourceAsStream("/catalog/$name.json")) { "no $name.json" }
        Json.parseToJsonElement(stream.use { it.readBytes().decodeToString() }).jsonObject
    }

    private fun items(file: String): List<JsonObject> =
        files.getValue(file).getValue("items").jsonArray.map { it.jsonObject }

    @Test
    fun `ids are unique within their file`() {
        val repeated = files.keys.flatMap { file ->
            val key = if (file == "systems") "tileId" else "id"
            items(file).groupingBy { it.getValue(key).jsonPrimitive.content }.eachCount()
                .filterValues { it > 1 }.keys.map { "$file: $it" }
        }
        assertEquals(emptyList(), repeated)
    }

    @Test
    fun `counts per box match the file's own _meta`() {
        files.keys.forEach { file ->
            val meta = files.getValue(file).getValue("_meta").jsonObject
            assertEquals(meta.getValue("itemCount").jsonPrimitive.int, items(file).size, file)
            val key = if (file == "strategy-cards") "set" else "expansion"
            val counted = items(file).mapNotNull { it[key]?.jsonPrimitive?.content }.groupingBy { it }.eachCount()
            val stated = meta.getValue("boxCounts").jsonObject.mapValues { it.value.jsonPrimitive.int }
            assertEquals(stated, counted, file)
        }
    }

    /** Every value under one of [keys], at any depth, with the item it stands in. */
    private fun texts(keys: Set<String>): List<Pair<String, String>> {
        val found = mutableListOf<Pair<String, String>>()
        fun walk(element: JsonElement, where: String) {
            when (element) {
                is JsonArray -> element.forEach { walk(it, where) }

                is JsonObject -> element.forEach { (key, value) ->
                    if (key in keys) found += "$where $key" to value.jsonPrimitive.content
                    walk(value, where)
                }

                else -> Unit
            }
        }
        files.keys.forEach { file -> items(file).forEach { walk(it, "$file ${it["id"] ?: it["tileId"]}") } }
        return found
    }

    @Test
    fun `no sentence of ours runs past 200 characters`() {
        val long = texts(setOf("summary", "special", "condition")).filter { it.second.length > 200 }
        assertEquals(emptyList(), long)
    }

    @Test
    fun `every summary is one line and not blank`() {
        val broken = texts(setOf("summary")).filter { (_, text) -> text.isBlank() || '\n' in text }
        assertEquals(emptyList(), broken)
    }

    @Test
    fun `every reference resolves`() {
        val factions = catalog.factions.map { it.id }.toSet()
        // The Keleres entries share their components, and the neutral units belong to nobody.
        val owners = factions + FactionId("keleres") + FactionId("neutral")
        val techs = catalog.technologies.map { it.id }.toSet()
        val units = catalog.units.map { it.id }.toSet()
        val planets = catalog.planets.map { it.id }.toSet()
        val tiles = catalog.systems.map { it.tileId }.toSet()
        val cards = catalog.strategyCards.map { it.id }.toSet()
        val points = catalog.vpSources.map { it.id }.toSet()
        val modifiers = catalog.combatModifiers.map { it.id }.toSet()
        val agendas = catalog.agendas.map { it.id }.toSet()
        val relics = catalog.relics.map { it.id }.toSet()
        val breakthroughs = catalog.breakthroughs.map { it.id }.toSet()

        val broken = mutableListOf<String>()
        fun <T> check(from: String, to: Collection<T?>, known: Set<T>) {
            to.filterNotNull().filterNot { it in known }.forEach { broken += "$from -> $it" }
        }

        catalog.strategyCards.forEach { check("card ${it.id}", listOf(it.replaces, it.supersededBy), cards) }
        catalog.factions.forEach {
            val from = "faction ${it.id}"
            check(from, it.homePlanets, planets)
            check(from, it.startingTech + it.factionTechs + it.startingTechChoice?.options.orEmpty(), techs)
            check(from, it.factionUnits, units)
            check(from, listOf(it.homeSystemTileId, it.mapTileId), tiles)
            check(from, listOf(it.variantOf, it.ruleFactionId, it.excludesFaction, it.flipsTo, it.flipsFrom), owners)
            check(from, listOf(it.breakthrough.id), breakthroughs)
        }
        catalog.technologies.forEach {
            val from = "tech ${it.id}"
            check(from, listOf(it.factionId), owners)
            check(from, listOf(it.supersededBy, it.unitUpgradeOf, it.flipSideId), techs)
            check(from, listOf(it.unitId), units)
            check(from, listOf(it.movedToBreakthroughId), breakthroughs)
        }
        catalog.units.forEach {
            val from = "unit ${it.id}"
            check(from, listOf(it.factionId), owners)
            check(from, listOf(it.upgradedBy, it.upgradesFrom, it.supersededBy), units)
            check(from, listOf(it.techId), techs)
        }
        catalog.planets.forEach {
            check("planet ${it.id}", listOf(it.tileId), tiles)
            check("planet ${it.id}", listOf(it.factionHome), owners)
            check("planet ${it.id}", listOf(it.vpSourceId), points)
        }
        catalog.systems.forEach {
            check("tile ${it.tileId}", it.planets, planets)
            check("tile ${it.tileId}", listOf(it.factionHome), owners)
        }
        catalog.combatModifiers.forEach {
            check("modifier ${it.id}", listOf(it.supersededBy), modifiers)
            val replaced = it.effects.filterIsInstance<CombatEffect.ReplaceEffect>().flatMap { effect -> effect.ids }
            check("modifier ${it.id}", replaced, modifiers)
            check("modifier ${it.id}", listOf((it.owner as? ModifierOwner.OfFaction)?.faction), factions)
        }
        catalog.agendas.forEach {
            check("agenda ${it.id}", listOf(it.vpSourceId), points)
            check("agenda ${it.id}", listOf(it.supersededBy), agendas)
        }
        catalog.relics.forEach {
            check("relic ${it.id}", listOf(it.vpSourceId), points)
            check("relic ${it.id}", listOf(it.combatModifierId), modifiers)
            check("relic ${it.id}", listOf(it.supersededBy), relics)
        }
        catalog.breakthroughs.forEach {
            check("breakthrough ${it.id}", it.factionIds + it.factionId, owners)
            check("breakthrough ${it.id}", listOf(it.flipsTo, it.flipsFrom), breakthroughs)
        }
        catalog.galacticEvents.forEach { check("event ${it.id}", listOf(it.vpSourceId), points) }

        assertEquals(emptyList(), broken)
    }
}
