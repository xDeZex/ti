package orrery.app.ui.combat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.dim
import orrery.catalog.RollType
import orrery.combat.Course
import orrery.combat.Fight
import orrery.combat.Moment
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.enemy

/**
 * The [Arena] where it stands beside the ships and the dock, in a window too low to stand above them: the round or how
 * it ended, and below it what was rolled, which has the rest of the height and never scrolls. [fight] is the battle as
 * it may be shown by now.
 */
@Composable
internal fun SidewaysArena(
    course: Course,
    fight: Fight,
    moment: Moment,
    told: String?,
    asked: Side?,
    salvos: Map<Side, Salvo?>,
    tumbles: Map<Side, Tumble>,
    shaken: Side?,
    onFast: (Boolean) -> Unit,
    cardTumble: Tumble,
    modifier: Modifier = Modifier,
) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val ending = course.ending(moment)
    if (ending != null) {
        // Not all of the ships that are left can be seen beside it.
        Outcome(course.now, ending, keeps = moment is Moment.Over)
    } else {
        Head(course, moment, onFast)
    }
    if (told != null) Told(told, course.cardDice(), cardTumble)
    if (course.showsDice(moment)) {
        if (course.fast) {
            HitCounts(course)
        } else {
            val open = shaken ?: asked
                // The dice that did it to them.
                ?: (moment as? Moment.Hit)?.side?.enemy
                ?: fight.lastToRoll(salvos)
            OpenDice(
                fight,
                open,
                salvos,
                tumbles,
                shaken,
                course.round(moment),
                course.roll(moment),
                course::changesToHits,
                Modifier.weight(1f),
            )
        }
    }
}

/** The dice of the side that is [open], under a tab with its result; the other side has only the tab. */
@Composable
private fun OpenDice(
    fight: Fight,
    open: Side,
    salvos: Map<Side, Salvo?>,
    tumbles: Map<Side, Tumble>,
    shaken: Side?,
    round: Int,
    roll: RollType,
    changes: (Side) -> String?,
    modifier: Modifier,
) = Column(modifier.fillMaxWidth()) {
    val ground = MaterialTheme.colorScheme.surfaceContainerLow
    val corner = MaterialTheme.shapes.medium
    val none = CornerSize(0.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Side.entries.forEach { side ->
            val salvo = salvos.getValue(side)
            Tab(
                side = side,
                result = if (salvo == null) {
                    fight.toCome(side)
                } else {
                    hitsText(hitsSoFar(remember(salvo) { grouped(salvo) }, salvo, tumbles.getValue(side)))
                },
                note = listOfNotNull(
                    salvo?.origin(round, roll),
                    changes(side).takeIf { salvo != null && tumbles.getValue(side).settled },
                ).joinToString(" · "),
                open = side == open,
                modifier = Modifier.weight(1f).background(
                    if (side == open) ground else Color.Transparent,
                    corner.copy(bottomStart = none, bottomEnd = none),
                ),
            )
        }
    }
    val under = if (open == Side.Attacker) corner.copy(topStart = none) else corner.copy(topEnd = none)
    Box(Modifier.weight(1f).background(ground, under).padding(horizontal = 12.dp, vertical = 8.dp)) {
        DiceLane(
            fight.waiting(open),
            salvos.getValue(open),
            tumbles.getValue(open),
            shaken == open,
            Modifier.fillMaxSize(),
            owner = LocalDuelists.current.inFull(open),
            tint = tintOf(open),
            fitted = true,
        )
    }
}

/** The [note] says which round the dice are from when that is over, and what was done to their hits. */
@Composable
private fun Tab(side: Side, result: String, note: String, open: Boolean, modifier: Modifier) = FlowRow(
    modifier.semantics(mergeDescendants = true) {}.padding(horizontal = 12.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    OfSide(
        side,
        LocalDuelists.current.name(side),
        type.bodyMedium,
        color = if (open) colors.onSurface else colors.dim,
        lines = 1,
    )
    Text(result, style = type.titleMedium)
    if (note.isNotEmpty()) Text(note, color = colors.dim, style = type.bodySmall)
}
