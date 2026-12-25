package orrery.app.ui.combat

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.dim
import orrery.combat.Fight
import orrery.combat.MOST_AT_ONCE
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.freeRoll

// Dice that a card has of its own. No ship rolls them, and what they do is for the players to say, by another play.

/** What a die shows at most. */
private const val HIGHEST = 10

/** The dice that [by] rolled for the card at this [place] among the plays, and from which number on they hit. */
internal data class CardDice(val by: Side, val faces: List<Int>, private val hitsOn: Int, private val place: Int) {
    val hits = faces.count(::hits)

    fun hits(face: Int) = face >= hitsOn

    /** In words, for where the dice are drawn beside it. */
    val told: String get() = "$rolled: $result"

    /** In words, [faces] and all. */
    val listed: String get() = "$rolled: ${faces.joinToString()}. ${result.capital()}"

    fun inGroups(): List<DieGroup> =
        grouped(faces.mapIndexed { at, face -> Die(at, "Card", hitsOn, face, worth = if (hits(face)) 1 else 0) })

    /** That they were rolled, and not what came of it. */
    val rolled: String get() = "${by.label} rolls ${dice(faces.size)} for a card"

    private val result get() = "${if (hits == 0) "no hit" else hitsText(hits)} with " +
        if (hitsOn == HIGHEST) "a $HIGHEST" else "$hitsOn or more"
}

/** What was rolled for the card at this [place] among the plays, or null when that was another play. */
internal fun Fight.cardDice(place: Int): CardDice? {
    val play = plays.getOrNull(place)?.play as? Play.FreeRoll ?: return null
    return CardDice(play.on, freeRoll(place).orEmpty(), play.hitsOn, place)
}

/** The [dice] as far as [tumble] has come, and once they lie what is left to do about their hits. */
@Composable
internal fun CardDiceRow(dice: CardDice, tumble: Tumble) {
    val lie = tumble.lies(dice)
    Box(
        Modifier.clearAndSetSemantics {
            contentDescription = "Dice of the card: ${if (lie) dice.faces.joinToString() else "Rolling"}"
        },
    ) {
        Dice(
            remember(dice) { dice.inGroups() },
            if (LocalLow.current) 28.dp else dieSize(dice.faces.size),
            dice,
            tumble,
            shaken = false,
            tintOf(dice.by),
        )
    }
    if (lie && dice.hits > 0) {
        Text(
            "The hits count for nothing until played: Play a card.",
            color = MaterialTheme.colorScheme.dim,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Rolls dice for a card that [by] has played. */
@Composable
internal fun RollForCard(by: Side, onPlay: (Play) -> Unit) = Section("Dice of a card") {
    var count by remember { mutableIntStateOf(1) }
    var hitsOn by remember { mutableIntStateOf(6) }
    Stepper("How many dice", count, { count = it }, 1..MOST_AT_ONCE)
    Stepper("They hit from", hitsOn, { hitsOn = it }, 1..HIGHEST)
    Padded {
        SecondaryButton("Roll ${dice(count)} for ${by.the}", { onPlay(Play.FreeRoll(by, count, hitsOn)) })
    }
}
