package orrery.app.ui.combat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalMine
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.concerns
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.combat.Course
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Side
import orrery.game.Seat
import orrery.game.log.GameState

// The battle where the two who fight it have a device each.

/**
 * What only the player of [seat] knows, and the battle waits for. Rolling is not among it: whoever has the dice at hand
 * does that for either side.
 *
 * @property words what it is, behind the name of the player: "2 hits to take"
 */
internal data class Due(val seat: Seat, val side: Side, val words: String)

/** Null also where it is not sure who plays the side. */
internal fun Fight.due(game: GameState): Due? {
    val (side, words) = when (val step = step) {
        is FightStep.TakeHits -> step.side to "${hitsText(step.hits)} to take"
        is FightStep.Choose -> step.side to "${matchup.field.pieces(2)} to choose"
        else -> return null
    }
    return game.playerOf(matchup.party(side))?.let { Due(it, side, words) }
}

/** Whether what [side] has to do is put forward here: not where it is known to be somebody else's, who has a device. */
@Composable
internal fun concerns(side: Side, fight: Fight, game: GameState?): Boolean =
    game?.playerOf(fight.matchup.party(side))?.let { concerns(it.id) } ?: true

/**
 * The way to a [battle] that is fought in this [game] on several devices, for who looks at the game. It asks for nothing,
 * but says so when the battle waits for a player of this device. Like the timer it has no line in a low window, and
 * stands in the bar there.
 */
@Composable
internal fun BattleWay(battle: Course, game: GameState, onOpen: () -> Unit) {
    if (LocalLow.current) return TextAction("Battle", onOpen)
    val due = battle.now.due(game)?.takeIf { it.seat.id in LocalMine.current }
    Box(Modifier.grouped().padding(start = sideMargin(), end = sideMargin(), top = 8.dp)) {
        ListRow(
            "Battle",
            onOpen,
            support = due?.let { "${it.seat.name}: ${it.words}" } ?: battle.place(),
            trailing = { Chevron() },
        )
    }
}
