package orrery.catalog

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** The product a piece of content first came in. The data files spell Thunder's Edge in three ways. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
enum class Box(val label: String) {
    @SerialName("base")
    Base("Base game"),

    @SerialName("pok")
    ProphecyOfKings("Prophecy of Kings"),

    @SerialName("thunders_edge")
    @JsonNames("te", "thunders-edge")
    ThundersEdge("Thunder's Edge"),

    @SerialName("codex1")
    Codex1("Codex I"),

    @SerialName("codex2")
    Codex2("Codex II"),

    @SerialName("codex3")
    Codex3("Codex III"),

    @SerialName("codex4")
    Codex4("Codex IV"),
}
