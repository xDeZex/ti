package orrery.app.ui.now

import androidx.compose.runtime.Composable
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.game.agenda.Choice
import orrery.game.agenda.laws
import orrery.game.agenda.word
import orrery.game.log.GameState
import orrery.game.setup.seat

/** The laws in play and what each elected, to read; nothing without a law. */
@Composable
internal fun LawsInPlay(state: GameState) {
    val laws = state.laws()
    if (laws.isEmpty()) return
    Section("Laws in play") {
        laws.forEach { law ->
            val elected = (law.elected as? Choice.Player)?.let { state.seat(it.seat) }
            ListRow(
                law.name,
                onClick = null,
                support = state.word(law.elected),
                leading = if (elected != null) ({ SeatGlyph(elected.color) }) else null,
            )
        }
    }
}
