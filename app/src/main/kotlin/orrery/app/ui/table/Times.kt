package orrery.app.ui.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import orrery.game.log.GameState
import orrery.store.Clock

/** The time now, looked at often enough for clocks that show minutes. A change of [game] looks again at once. */
@Composable
internal fun rememberNow(clock: Clock, game: GameState): Long {
    val now by produceState(clock.now(), clock, game) {
        while (true) {
            value = clock.now()
            delay(LOOK_AGAIN)
        }
    }
    return now
}

private const val LOOK_AGAIN = 5_000L

/** "12 min", "1 h 05". Without seconds: a number that never rests draws every eye at the table. */
internal fun spell(millis: Long): String {
    val minutes = millis / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)}"
}
