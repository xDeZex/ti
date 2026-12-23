package orrery.app.ui.players

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.TextAction
import orrery.game.Seat

/** The Add at a group's heading; [what] tells a screen reader, and a test, which one it is. */
@Composable
internal fun AddAction(what: String, onClick: () -> Unit) {
    if (LocalReadOnly.current) return
    TextAction("Add", onClick, Modifier.semantics { contentDescription = what })
}

/** The sheet that [seat] takes things from: it stays open for more, until its cross or back. */
@Composable
internal fun AddSheet(title: String, seat: Seat, onClose: () -> Unit, content: @Composable () -> Unit) =
    Sheet("${seat.name}: $title", onClose, glyph = { SeatGlyph(seat.color) }) { content() }

/** Removing is rare, so it is in the menu of the [item], not under a tap on its name. */
@Composable
internal fun RemoveMenu(item: String, onRemove: () -> Unit) = RowMenu(item, listOf(MenuAct("Remove", run = onRemove)))

/** A line in a group that only informs. */
@Composable
internal fun Line(text: String) = Padded { Text(text, style = MaterialTheme.typography.bodyLarge) }
