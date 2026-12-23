package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatTile
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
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
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/**
 * Who still owes an answer to the strategy card being played. It goes away with the last answer, or in one tap; while
 * the new speaker is owed that tap is not the thing to do next.
 */
@Composable
internal fun SecondariesPanel(
    state: GameState,
    action: StrategicAction,
    onAct: (Command) -> Unit,
    onScore: () -> Unit,
    busy: Boolean,
) {
    val owed = state.speakerOwed()
    ActionPane(
        dock = {
            Acts(null) {
                val close = { onAct { closeSecondaries() } }
                if (owed) {
                    SecondaryButton("Everyone's done", close, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton("Everyone's done", close, Modifier.fillMaxWidth())
                }
            }
        },
        hint = if (owed) "First: who is the new speaker?" else null,
        busy = busy,
    ) {
        val card = state.setup.ruleset.strategyCard(action.card)
        val player = state.seat(action.seat)
        if (card != null && player != null) {
            SeatTitle(
                player,
                "${player.name} plays ${card.initiative} ${card.name}",
                support = "Others may: ${card.secondary.joinToString(" ")} ${words(card.secondaryCost)}",
            )
            if (card.scoresPoints) Section(card.name) { ListRow("Open score", onScore, trailing = { Chevron() }) }
        }
        if (owed) {
            Section("Who is the new speaker?") {
                Padded {
                    val others = state.seatsPlaying().filter { it.id != state.speaker() }
                    SeatChips(others, { seat -> onAct { giveSpeaker(seat.id) } })
                }
            }
        }
        Section("Who follows?") { Padded { Followers(state, action, onAct) } }
    }
}

@Composable
private fun Followers(state: GameState, action: StrategicAction, onAct: (Command) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val type = MaterialTheme.typography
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
