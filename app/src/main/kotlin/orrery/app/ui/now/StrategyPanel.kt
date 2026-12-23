package orrery.app.ui.now

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PinnedPane
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.catalog.StrategyCard
import orrery.game.SeatId
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.giveZeroToken
import orrery.game.round.pick
import orrery.game.round.picksToCome
import orrery.game.round.speaker
import orrery.game.round.startActionPhase
import orrery.game.round.zeroToken
import orrery.game.setup.nameOf
import orrery.game.setup.seatsPlaying

/** One tap per pick; the picker moves on by itself. After the last pick it shows the turn order that came of it. */
@Composable
internal fun StrategyPanel(state: GameState, onAct: (Command) -> Unit) {
    val toCome = state.picksToCome()
    PinnedPane(
        buttons = {
            val start = { onAct { startActionPhase() } }
            if (toCome.isEmpty()) {
                PrimaryButton("Start action phase", start, Modifier.fillMaxWidth())
            } else {
                QuietButton("Start action phase", start, Modifier.fillMaxWidth())
            }
        },
    ) {
        Text("Round ${state.round.number} · Strategy", style = MaterialTheme.typography.titleLarge)
        if (toCome.isEmpty()) TurnOrder(state, onAct) else Picking(state, toCome, onAct)
    }
}

@Composable
private fun Picking(state: GameState, toCome: List<SeatId>, onAct: (Command) -> Unit) {
    Text("${state.nameOf(toCome.first())} picks", style = MaterialTheme.typography.displayMedium)
    val then = toCome.drop(1).joinToString { state.nameOf(it) }
    Text(
        listOf("Speaker: ${state.nameOf(state.speaker())}", if (then.isEmpty()) "last pick" else "then $then")
            .joinToString(" · "),
        style = MaterialTheme.typography.bodyLarge,
    )
    state.setup.ruleset.strategyCards().chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            pair.forEach { card -> CardChoice(state, card, Modifier.weight(1f)) { onAct { pick(card.id) } } }
        }
    }
}

/** A strategy card with who took it, or with the trade goods that come with taking it. */
@Composable
private fun CardChoice(state: GameState, card: StrategyCard, modifier: Modifier, onPick: () -> Unit) {
    val holder = state.round.picks[card.id]?.let(state::nameOf)
    val goods = state.round.tradeGoods[card.id] ?: 0
    val note = holder ?: if (goods > 0) "+$goods TG" else ""
    val spoken = listOfNotNull(
        "${card.initiative} ${card.name}",
        holder?.let { "taken by $it" },
        "$goods trade goods".takeIf { goods > 0 },
    ).joinToString()
    val colors = MaterialTheme.colorScheme
    Surface(
        onPick,
        modifier.semantics { contentDescription = spoken },
        enabled = holder == null,
        shape = MaterialTheme.shapes.medium,
        color = if (holder == null) colors.surfaceContainer else colors.surface,
        contentColor = colors.onSurface.copy(alpha = if (holder == null) 1f else 0.7f),
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Text("${card.initiative}", style = MaterialTheme.typography.headlineMedium)
            Column {
                Text(card.name, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                if (note.isNotEmpty()) {
                    Text(
                        note,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun TurnOrder(state: GameState, onAct: (Command) -> Unit) {
    Text("Turn order", style = MaterialTheme.typography.displayMedium)
    SeatOrder(state)
    val left = state.setup.ruleset.strategyCards().filter { it.id !in state.round.picks }
    if (left.isNotEmpty()) {
        Text(
            "1 trade good on each card left: ${left.joinToString { it.name }}.",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    var moving by remember(state) { mutableStateOf(false) }
    if (moving) {
        Text("Who has the 0 token?", style = MaterialTheme.typography.titleLarge)
        SeatChoice(state.seatsPlaying().filter { it.id != state.zeroToken() }) { seat -> onAct { giveZeroToken(seat) } }
        if (state.round.zeroToken != null) QuietButton("Put it back", { onAct { giveZeroToken(null) } })
    } else {
        QuietButton("0 token: ${state.zeroToken()?.let(state::nameOf) ?: "nobody"}", { moving = true })
    }
}
