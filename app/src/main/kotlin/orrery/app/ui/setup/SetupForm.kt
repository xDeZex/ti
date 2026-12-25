package orrery.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.Window
import orrery.app.ui.design.grouped
import orrery.app.ui.design.isCrowded
import orrery.app.ui.design.isTyping
import orrery.app.ui.design.touchTarget
import orrery.game.log.Advice

/**
 * The form between its top bar and its dock: [before], the [players] and [after] in one column, or the players beside
 * the rest on a tablet. Above Start stand why there is no game yet and what the table may want to know. While somebody
 * types they give their room to the field.
 */
@Composable
internal fun SetupForm(
    support: String,
    acts: List<MenuAct>,
    advice: List<Advice>,
    failure: String?,
    onBack: () -> Unit,
    onStart: () -> Unit,
    before: @Composable () -> Unit,
    players: @Composable () -> Unit,
    after: @Composable () -> Unit,
) = Window {
    Column(Modifier.safeDrawingPadding()) {
        val typing = isTyping()
        if (!isCrowded()) TopBar("New game", onBack, support, acts)
        Box(Modifier.weight(1f)) {
            TwoPanes(side = players) {
                ActionPane(
                    dock = if (typing) {
                        null
                    } else {
                        {
                            if (failure != null || advice.isNotEmpty()) {
                                Tiles {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        failure?.let { Problem(it) }
                                        advice.forEach { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
                                    }
                                }
                            }
                            Acts(secondary = null) { PrimaryButton("Start", onStart) }
                        }
                    },
                ) { expanded ->
                    before()
                    if (!expanded) players()
                    after()
                }
            }
        }
    }
}

/** The ways to leave a choice to chance. */
@Composable
internal fun DrawLots(acts: List<MenuAct>) = Box {
    var open by remember { mutableStateOf(false) }
    TextAction("Draw lots", { open = true })
    DropdownMenu(open, { open = false }, Modifier.grouped()) {
        acts.forEach { act ->
            DropdownMenuItem(
                text = { Text(act.text, style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    open = false
                    act.run()
                },
                Modifier.heightIn(min = touchTarget()),
            )
        }
    }
}

/** What "Pick from N" dealt to a seat: a tap takes one. */
@Composable
internal fun Offers(factions: List<String>, onTake: (Int) -> Unit) = Padded {
    Text("Take one:", style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        factions.forEachIndexed { index, name -> ToggleChip(name, on = false) { onTake(index) } }
    }
}

/** One place up or down the table order; [onMove] gets -1 or 1. */
@Composable
internal fun Moves(number: Int, count: Int, onMove: (Int) -> Unit) = Padded {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("Move up", "Move player $number up", -1), Triple("Move down", "Move player $number down", 1))
            .forEach { (text, description, by) ->
                SecondaryButton(
                    text,
                    { onMove(by) },
                    Modifier.weight(1f).semantics { contentDescription = description },
                    enabled = number - 1 + by in 0 until count,
                )
            }
    }
}
