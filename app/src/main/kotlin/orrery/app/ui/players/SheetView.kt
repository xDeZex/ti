package orrery.app.ui.players

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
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
    // What moves to another place when the window changes keeps what is open in it.
    val technologies = remember {
        movableContentOf { now: GameState, of: Seat, act: (Command) -> Unit -> Technologies(now, of, act) }
    }
    val planets = remember {
        movableContentOf { now: GameState, of: Seat, act: (Command) -> Unit -> PlanetList(now, of, act) }
    }
    val rest = remember {
        movableContentOf { now: GameState, of: Seat, act: (Command) -> Unit, about: (FactionId) -> Unit ->
            Column(verticalArrangement = Apart) {
                now.faction(of.id)?.let { faction ->
                    Section(null) { ListRow("About ${faction.name}", { about(faction.id) }, trailing = { Chevron() }) }
                }
                LeaderList(now, of, act)
                RelicList(now, of, act)
                NoteField(now, of, act)
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxWidth(), Apart) {
            Column(Modifier.weight(STEPPERS), Apart) {
                counters()
                planets(state, seat, onAct)
            }
            Column(Modifier.weight(1f), Apart) {
                technologies(state, seat, onAct)
                rest(state, seat, onAct, onAbout)
            }
        }
    } else {
        counters()
        technologies(state, seat, onAct)
        planets(state, seat, onAct)
        rest(state, seat, onAct, onAbout)
    }
}
