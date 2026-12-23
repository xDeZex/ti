package orrery.app.ui.players

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.NoAction
import orrery.app.ui.design.Padded
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.unlessReadOnly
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
internal fun Counters(state: GameState, seat: Seat, onAct: (Command) -> Unit, beside: Boolean) {
    @Composable
    fun counter(label: String, counter: Counter) {
        val value = state.count(seat.id, counter)
        val change = unlessReadOnly { to: Int -> onAct { adjustCounter(seat.id, counter, to - value) } }
        Stepper(label, value, change, 0..Int.MAX_VALUE)
    }

    Section("Trade goods and tokens", action = if (beside) ({ NoAction() }) else null) {
        counter("Trade goods", Counter.TradeGoods)
        counter("Commodities", Counter.Commodities)
        val limit = state.commodityCap(seat.id)?.let { "Commodity limit $it" }
        val over = state.commodityAdvice(seat.id)?.text
        if (limit != null || over != null) Line(listOfNotNull(limit, over).joinToString("\n"))
        Padded {
            Text("Command tokens: ${state.commandTokens(seat.id)}", style = MaterialTheme.typography.titleMedium)
        }
        counter("Tactic", Counter.Tactic)
        counter("Fleet", Counter.Fleet)
        counter("Strategy", Counter.Strategy)
        state.commandTokenAdvice(seat.id)?.let { Line(it.text) }
    }
}
