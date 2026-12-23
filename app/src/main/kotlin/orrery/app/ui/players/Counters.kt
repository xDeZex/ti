package orrery.app.ui.players

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import orrery.app.ui.design.Stepper
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.commandTokenAdvice
import orrery.game.sheet.commandTokens
import orrery.game.sheet.commodityAdvice
import orrery.game.sheet.commodityCap
import orrery.game.sheet.count

@Composable
internal fun Counters(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    @Composable
    fun counter(label: String, counter: Counter) {
        val value = state.count(seat.id, counter)
        Stepper(
            label,
            value,
            { onAct { adjustCounter(seat.id, counter, it - value) } },
            0..Int.MAX_VALUE,
            Modifier.fillMaxWidth(),
        )
    }

    counter("Trade goods", Counter.TradeGoods)
    counter("Commodities", Counter.Commodities)
    state.commodityCap(seat.id)?.let { Text("Limit $it", style = MaterialTheme.typography.bodyMedium) }
    state.commodityAdvice(seat.id)?.let { Text(it.text, style = MaterialTheme.typography.bodyLarge) }

    Text("Command tokens: ${state.commandTokens(seat.id)}", style = MaterialTheme.typography.titleLarge)
    counter("Tactic", Counter.Tactic)
    counter("Fleet", Counter.Fleet)
    counter("Strategy", Counter.Strategy)
    state.commandTokenAdvice(seat.id)?.let { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
}
