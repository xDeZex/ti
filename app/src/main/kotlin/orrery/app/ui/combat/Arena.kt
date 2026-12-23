package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Segments
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.grouped
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.Squad

/**
 * The round or how it all ended, and what was rolled: the dice in their [lanes], or their result alone. At the end only
 * dice that ended it still count: those of a last round without a hit.
 */
@Composable
internal fun Arena(course: Course, moment: Moment, onFast: (Boolean) -> Unit, lanes: @Composable () -> Unit) {
    val over = moment as? Moment.Over
    val dice = over == null || Side.entries.mapNotNull(course::salvo).run { isNotEmpty() && all { it.hits == 0 } }
    val top = @Composable { if (over == null) Head(course, moment, onFast) else Outcome(course.now, over.ending) }
    val rolled = @Composable { if (course.fast) HitCounts(course) else lanes() }
    if (LocalLow.current && moment is Moment.Hit) {
        // One line, so that the ships to choose from show under it.
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(course, moment)
            Box(Modifier.weight(1f)) { rolled() }
            Pace(course.fast, onFast)
        }
    } else if (LocalLow.current && dice) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { top() }
            Box(Modifier.weight(3f)) { rolled() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            top()
            if (dice) rolled()
        }
    }
}

@Composable
private fun HitCounts(course: Course) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Side.entries.forEach { side -> HitCount(side, course.now.salvos.lastOrNull { it.side == side }) }
}

@Composable
private fun Head(course: Course, moment: Moment, onFast: (Boolean) -> Unit) =
    // Beside the dice, in a low window, the two have no width for one line.
    FlowRow(
        Modifier.fillMaxWidth(),
        Arrangement.SpaceBetween,
        Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Round(course, moment)
        Pace(course.fast, onFast)
    }

@Composable
private fun Round(course: Course, moment: Moment) = Column {
    Text(
        "Round ${course.round(moment)}",
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
    val leaves = course.now.retreating
    if (leaves != null && !course.now.canAnnounce) {
        Text("${leaves.label} retreats after it", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Pace(fast: Boolean, onFast: (Boolean) -> Unit) = Box(Modifier.grouped()) {
    Segments(listOf(false, true), fast, { if (it) "Fast" else "Normal" }, onFast)
}

@Composable
private fun RowScope.HitCount(side: Side, salvo: Salvo?) = Surface(
    Modifier.weight(1f),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val round = salvo?.let { "${if (it.hits == 1) "hit" else "hits"} in round ${it.round}" } ?: "not rolled yet"
    Column(
        Modifier.padding(if (LocalLow.current) 4.dp else 12.dp).clearAndSetSemantics {
            contentDescription = "${side.label}: ${listOfNotNull(salvo?.hits, round).joinToString(" ")}"
            liveRegion = LiveRegionMode.Polite
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(side.label, style = MaterialTheme.typography.titleMedium)
        val type = MaterialTheme.typography
        val low = LocalLow.current
        Text("${salvo?.hits ?: "–"}", style = if (low) type.headlineMedium else type.displayLarge)
        Text(round, style = MaterialTheme.typography.bodyMedium)
    }
}

/** How it ended, and what is left of it. */
@Composable
internal fun Outcome(fight: Fight, ending: Ending) = StageTitle(
    when (ending) {
        is Ending.Won -> "${ending.side.label} wins"
        is Ending.Retreated -> "${ending.side.label} retreats"
        Ending.BothGone -> "Nobody is left"
        Ending.Stalemate -> "Neither side can hit"
    },
    listOfNotNull("The attacker has to retreat".takeIf { ending == Ending.Stalemate })
        .plus(Side.entries.mapNotNull { side -> left(fight.squads(side))?.let { "${side.label} keeps $it" } })
        .plus("Over in round ${fight.round}")
        .joinToString("\n"),
)

private fun left(squads: List<Squad>): String? = squads.filter { it.standing > 0 }
    .joinToString { squad ->
        "${squad.standing} ${squad.card.name}" + if (squad.damaged > 0) " (${squad.damaged} damaged)" else ""
    }
    .ifEmpty { null }
