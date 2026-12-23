package orrery.game.round

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The status phase in its order; [text] tells the table what to do. */
@Serializable
enum class StatusStep(val text: String) {
    @SerialName("score")
    ScoreObjectives("Score objectives, in initiative order"),

    @SerialName("reveal")
    RevealObjective("Reveal a public objective"),

    @SerialName("actionCards")
    DrawActionCards("Draw action cards"),

    @SerialName("removeTokens")
    RemoveCommandTokens("Take command tokens off the board"),

    @SerialName("gainTokens")
    GainCommandTokens("Gain command tokens and redistribute"),

    @SerialName("readyCards")
    ReadyCards("Ready exhausted cards"),

    @SerialName("repair")
    RepairUnits("Repair damaged units"),

    @SerialName("returnCards")
    ReturnStrategyCards("Return strategy cards"),
}
