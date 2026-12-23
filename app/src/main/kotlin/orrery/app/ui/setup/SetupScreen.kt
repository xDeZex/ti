package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Page
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.catalog.RulesetConfig
import orrery.game.event.GameEvent
import orrery.game.setup.SEAT_COUNTS
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats

/** [onStart] gets the first act of the new game. */
@Composable
fun SetupScreen(onStart: (List<GameEvent>) -> Unit, onBack: () -> Unit) {
    var count by rememberSaveable { mutableIntStateOf(6) }
    Page {
        QuietButton("Back", onBack)
        Text("New game", style = MaterialTheme.typography.displaySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SEAT_COUNTS.forEach { FilterChip(it == count, { count = it }, { Text("$it players") }) }
        }
        PrimaryButton(
            "Start",
            {
                onStart(createGame(defaultSeats(count), RulesetConfig(false, false, 10, emptySet())))
            },
        )
    }
}
