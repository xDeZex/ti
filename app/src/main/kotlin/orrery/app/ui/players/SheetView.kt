package orrery.app.ui.players

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Section
import orrery.catalog.FactionId
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.sheet.faction

private val Apart = Arrangement.spacedBy(24.dp)

/**
 * A column with steppers needs this much more than the other: in an even half "Commodities" breaks between the keys.
 */
private const val STEPPERS = 1.3f

/**
 * Everything kept for one seat, in two columns where [wide], so that trade goods and technologies are both in sight.
 * Whose it is stands above. [onAbout] leads to the faction's entry.
 */
@Composable
internal fun SheetView(
    state: GameState,
    seat: Seat,
    onAct: (Command) -> Unit,
    wide: Boolean,
    onAbout: (FactionId) -> Unit,
) {
    val counters = @Composable { Counters(state, seat, onAct, beside = wide) }
    val technologies = @Composable { Technologies(state, seat, onAct) }
    val planets = @Composable { PlanetList(state, seat, onAct) }
    val rest = @Composable {
        state.faction(seat.id)?.let { faction ->
            Section(null) { ListRow("About ${faction.name}", { onAbout(faction.id) }, trailing = { Chevron() }) }
        }
        LeaderList(state, seat, onAct)
        RelicList(state, seat, onAct)
        NoteField(state, seat, onAct)
    }
    if (wide) {
        Row(Modifier.fillMaxWidth(), Apart) {
            Column(Modifier.weight(STEPPERS), Apart) {
                counters()
                planets()
            }
            Column(Modifier.weight(1f), Apart) {
                technologies()
                rest()
            }
        }
    } else {
        counters()
        technologies()
        planets()
        rest()
    }
}
