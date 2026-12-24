package orrery.app.ui.frontier

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.random.Random
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.Key
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.touchTarget
import orrery.game.SeatId
import orrery.game.frontier.FractureRoll
import orrery.game.frontier.fractureRoller
import orrery.game.frontier.isFractureOpen
import orrery.game.frontier.rollFracture
import orrery.game.frontier.setFractureOpen
import orrery.game.frontier.styxHolder
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.setup.nameOf

/** Whether the Fracture is in play, with the way to correct it, and Styx once it is. */
@Composable
internal fun Fracture(state: GameState, onAct: (Command) -> Unit) {
    val open = state.isFractureOpen()
    Section("The Fracture") {
        ListRow(
            if (open) "In play" else "Not in play",
            onClick = null,
            support = state.frontier.lastRoll?.let { state.outcome(it) },
        )
        if (!LocalReadOnly.current) {
            if (state.fractureRoller() != null) {
                val without = "Go on without the roll that is due"
                ListRow("No roll", { onAct { setFractureOpen(false, wasOpen = open) } }, support = without)
            }
            val toggle = if (open) "Close Fracture" else "Open Fracture"
            ListRow(toggle, { onAct { setFractureOpen(!open, wasOpen = open) } })
        }
    }
    if (open || state.styxHolder() != null) Styx(state, onAct)
}

/** What the dock says and holds about the roll; both null while there is nothing to roll or to read. */
internal class RollDock(val hint: String? = null, val dock: (@Composable DockScope.() -> Unit)? = null)

/** The roll someone owes for the Fracture, by the app or typed from a real die, and then what it showed. */
@Composable
internal fun rollDock(state: GameState, onAct: (Command) -> Unit, random: Random): RollDock {
    // The roll just made here, until it is read. An undo takes it off the screen too.
    var made by remember { mutableStateOf<FractureRoll?>(null) }
    val shown = made?.takeIf { it == state.frontier.lastRoll }
    val roller = state.fractureRoller()
    var typing by remember(roller) { mutableStateOf(false) }
    BackHandler(enabled = typing) { typing = false }

    val outcome = shown?.let { state.outcome(it) }
    if (roller == null) {
        if (outcome == null) return RollDock()
        return RollDock(outcome) { Acts(null) { SecondaryButton("OK", { made = null }) } }
    }

    fun roll(seat: SeatId, value: Int) {
        made = FractureRoll(seat, value)
        onAct { rollFracture(seat, value) }
    }
    val rules = state.setup.ruleset
    val opensOn = rules.fractureOpensOn.joinToString(" or ")
    val due = "${state.nameOf(roller)} rolls for the Fracture. It opens on $opensOn."
    val hint = listOfNotNull(outcome, due).joinToString("\n")
    if (typing) {
        return RollDock(hint) {
            Tiles {
                rules.fractureDie.forEach { value ->
                    Key(
                        "$value",
                        { roll(roller, value) },
                        Modifier.size(touchTarget()),
                        description = "The die shows $value",
                    )
                }
                // A tile is as wide as a key, which cuts the word off.
                IconAction(OrreryIcons.Close, "Cancel") { typing = false }
            }
        }
    }
    return RollDock(hint) {
        Acts({ SecondaryButton("Real die", { typing = true }) }) {
            // Thrown in the tap: a command may be run more than once.
            PrimaryButton("Roll", { roll(roller, rules.fractureDie.random(random)) })
        }
    }
}

private fun GameState.outcome(roll: FractureRoll): String {
    val opened = roll.value in setup.ruleset.fractureOpensOn
    return "${nameOf(roll.seat)} rolled ${roll.value}. The Fracture ${if (opened) "opens" else "stays closed"}."
}
