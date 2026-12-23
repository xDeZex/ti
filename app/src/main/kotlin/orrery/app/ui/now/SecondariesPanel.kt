package orrery.app.ui.now

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.PinnedPane
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatTile
import orrery.catalog.SecondaryCost
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.StrategicAction
import orrery.game.round.answerSecondary
import orrery.game.round.closeSecondaries
import orrery.game.round.followers
import orrery.game.round.giveSpeaker
import orrery.game.round.speaker
import orrery.game.round.speakerOwed
import orrery.game.setup.nameOf
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/**
 * Who still owes an answer to the strategy card being played. It goes away with the last answer, or in one tap.
 * [onScore] is null where the score is on screen already.
 */
@Composable
internal fun SecondariesPanel(
    state: GameState,
    action: StrategicAction,
    onAct: (Command) -> Unit,
    onScore: (() -> Unit)?,
) = PinnedPane(
    buttons = { PrimaryButton("Everyone's done", { onAct { closeSecondaries() } }, Modifier.fillMaxWidth()) },
) { expanded ->
    val type = MaterialTheme.typography
    val card = state.setup.ruleset.strategyCard(action.card) ?: return@PinnedPane
    Text(
        "${state.nameOf(action.seat)} plays ${card.initiative} ${card.name}",
        style = if (expanded) type.displayMedium else type.headlineLarge,
    )
    if (card.scoresPoints && onScore != null) QuietButton("Open score", onScore)
    if (state.speakerOwed()) {
        Text("Who is the new speaker?", style = type.titleLarge)
        SeatChoice(state.seatsPlaying().filter { it.id != state.speaker() }) { seat -> onAct { giveSpeaker(seat) } }
    }
    Text("Others may: ${card.secondary.joinToString(" ")} ${words(card.secondaryCost)}", style = type.bodyLarge)
    state.followers().mapNotNull(state::seat).forEach { seat ->
        SeatTile(seat, active = false, passed = seat.id in state.round.passed, Modifier.fillMaxWidth()) {
            when (action.answers[seat.id]) {
                true -> Text("Done", style = type.titleMedium)

                false -> Text("Skipped", style = type.titleMedium)

                null -> listOf("Done" to true, "Skip" to false).forEach { (answer, used) ->
                    QuietButton(
                        answer,
                        { onAct { answerSecondary(seat.id, used) } },
                        Modifier.semantics { contentDescription = "${seat.name}: $answer" },
                    )
                }
            }
        }
    }
}

private fun words(cost: SecondaryCost): String {
    val tokens = when (cost.strategyTokens) {
        0 -> null
        1 -> "1 strategy token"
        else -> "${cost.strategyTokens} strategy tokens"
    }
    return listOfNotNull(tokens, cost.other).joinToString("; ", prefix = "Cost: ", postfix = ".")
}
