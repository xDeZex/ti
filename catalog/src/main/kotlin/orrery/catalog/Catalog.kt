package orrery.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** All game facts. Loading parses every data file, so do it once and off the main thread. */
class Catalog(val strategyCards: List<StrategyCard>) {
    companion object {
        fun load(): Catalog = Catalog(strategyCards = items("strategy-cards"))
    }
}

/** The shape every data file shares; its `_meta` is for people. */
@Serializable
private class DataFile<T>(val items: List<T>)

private val json = Json { ignoreUnknownKeys = true }

private inline fun <reified T> items(file: String): List<T> {
    val path = "/catalog/$file.json"
    val stream = checkNotNull(Catalog::class.java.getResourceAsStream(path)) { "missing resource $path" }
    return json.decodeFromString<DataFile<T>>(stream.use { it.readBytes().decodeToString() }).items
}
