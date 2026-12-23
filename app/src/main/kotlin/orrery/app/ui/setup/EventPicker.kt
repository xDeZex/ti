package orrery.app.ui.setup

import androidx.compose.runtime.Composable
import orrery.app.ui.design.Section
import orrery.app.ui.design.SwitchRow
import orrery.catalog.GalacticEvent
import orrery.catalog.GalacticEventId

/** The galactic events in play, any number of [events]. */
@Composable
internal fun EventPicker(
    events: List<GalacticEvent>,
    chosen: Set<GalacticEventId>,
    onChoose: (Set<GalacticEventId>) -> Unit,
    onBack: () -> Unit,
    inGame: Boolean = false,
) = Picker("Galactic events", onBack, inGame) {
    Section(null) {
        events.forEach { event ->
            val on = event.id in chosen
            SwitchRow(
                event.name,
                checked = on,
                onChange = { onChoose(if (it) chosen + event.id else chosen - event.id) },
                support = event.summary,
            )
        }
    }
}
