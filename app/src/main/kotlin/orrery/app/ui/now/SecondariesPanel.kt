package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalMine
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.concerns
import orrery.app.ui.design.touchTarget
import orrery.app.ui.design.unlessReadOnly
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
import orrery.game.score.hasImperialPoint
import orrery.game.score.scoreImperial
import orrery.game.setup.seat
import orrery.game.setup.seatsPlaying

/**
 * Who still owes an answer to the strategy card being played. It goes away with the last answer, or in one tap; while
 * the new speaker is owed that tap is not the thing to do next, nor where another player than the card's plays.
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
                val close = { onAct { closeSecondaries(action.card) } }
                if (owed || !concerns(action.seat)) {
                    SecondaryButton("Everyone's done", close, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton("Everyone's done", close, Modifier.fillMaxWidth())
                }
            }
        },
        hint = if (owed) "First: who is the new speaker?" else null,
        busy = busy,
    ) {
        // Closer together where height is short, to have a row to answer in sight.
        Column(verticalArrangement = Arrangement.spacedBy(if (LocalLow.current) 8.dp else 24.dp)) {
            val card = state.setup.ruleset.strategyCard(action.card)
            val player = state.seat(action.seat)
            // Where height is short the rows to answer come first, and what the card gives the others after them.
            val short = shortOfHeight()
            val may = card?.let { "Others may: ${it.secondary.joinToString(" ")} ${words(it.secondaryCost)}" }
            // What the player of the card does, for the table to see it without reading the card upside down.
            val own = if (card != null && player != null) "${player.name}: ${card.primary.joinToString(" ")}" else null
            val above = may.takeUnless { short }
            if (card != null && player != null) {
                SeatTitle(player, "${player.name} plays ${card.initiative} ${card.name}", above)
                if (card.scoresPoints) {
                    Section(card.name) {
                        ImperialPoint(state.hasImperialPoint(action.seat)) { onAct { scoreImperial(action.seat) } }
                        ListRow("Score objectives", onScore, trailing = { Chevron() })
                    }
                }
            }
            if (owed && !LocalReadOnly.current) {
                Section("New speaker") {
                    Padded {
                        val others = state.seatsPlaying().filter { it.id != state.speaker() }
                        val from = state.speaker()
                        SeatChips(others, { seat -> onAct { giveSpeaker(seat.id, from) } })
                    }
                }
            }
            Followers(state, action, onAct)
            if (short && may != null) Text(may, style = MaterialTheme.typography.bodyLarge)
            // It stands under the answers, so that none of them moves down for it.
            if (own != null) Text(own, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The point for holding Mecatol Rex. Once it is [given] the row stays and says so; undo takes the point back. */
@Composable
private fun ImperialPoint(given: Boolean, onGive: () -> Unit) = ListRow(
    "+1 Imperial",
    if (given) null else unlessReadOnly(onGive),
    support = if (given) "Counted" else "For holding Mecatol Rex",
)

/**
 * One row per follower, as high after the answer as before it, so that no row moves under a finger; the last answer
 * closes the panel, and until then each can be changed. The players of this device come first, and the one of them who has yet to answer is marked. Where a
 * name would be cut beside the answers, they all go on a line of their own.
 */
@Composable
private fun Followers(state: GameState, action: StrategicAction, onAct: (Command) -> Unit) = BoxWithConstraints {
    val mine = LocalMine.current
    val seats = state.followers().mapNotNull(state::seat).sortedByDescending { it.id in mine }
    val beside = namesFitBesideAnswers(seats.map { it.name }, constraints.maxWidth)
    val readOnly = LocalReadOnly.current
    val awaited = seats.firstOrNull { it.id in mine && it.id !in action.answers }
    Section("Who follows?") {
        seats.forEach { seat ->
            val answer = action.answers[seat.id]
            val standing = when {
                seat == awaited -> SeatState.Active
                seat.id in state.round.passed -> SeatState.Passed
                else -> SeatState.Waiting
            }
            // Where nothing can be answered, an open question shows no answers to tap.
            val asked = answer != null || !readOnly
            val answers: @Composable (Modifier) -> Unit = { modifier ->
                Segments(
                    listOf(true, false),
                    selected = answer,
                    label = ::answerWord,
                    onSelect = unlessReadOnly { used: Boolean ->
                        onAct { answerSecondary(seat.id, used, action.card, was = answer) }
                    },
                    modifier = modifier,
                    description = { "${seat.name}: ${answerWord(it)}" },
                )
            }
            if (beside) {
                SeatRow(seat, standing, trailing = { if (asked) answers(Modifier) }, activeSays = TO_ANSWER)
            } else {
                Column {
                    SeatRow(seat, standing, activeSays = TO_ANSWER)
                    if (asked) answers(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                }
            }
        }
    }
}

/** The turn is that of the card's player. */
private const val TO_ANSWER = "Has yet to answer"

private fun answerWord(used: Boolean) = if (used) "Done" else "Skip"

/** Whether every name has its words whole on the two lines a [SeatRow] gives it, with the answers at its end. */
@Composable
private fun namesFitBesideAnswers(names: List<String>, width: Int): Boolean {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    val (answers, around) = with(LocalDensity.current) {
        val word = listOf(true, false).maxOf {
            measurer.measure(answerWord(it), type.bodyLarge.copy(fontWeight = FontWeight.SemiBold)).size.width
        }
        // Two segments of one width; then the row's edges, the glyph and the two gaps.
        2 * maxOf(word + 24.dp.roundToPx(), touchTarget().roundToPx()) to (32 + 28 + 24).dp.roundToPx()
    }
    val room = width - answers - around
    return room > 0 && names.all { name ->
        name.split(' ').all { measurer.measure(it, type.titleLarge, softWrap = false).size.width <= room } &&
            measurer.measure(name, type.titleLarge, constraints = Constraints(maxWidth = room)).lineCount <= 2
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
