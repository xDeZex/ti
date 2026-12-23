package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.dim
import orrery.catalog.RollType
import orrery.combat.Fight
import orrery.combat.Salvo
import orrery.combat.Side

/** More dice than this take three lines or more of a phone. */
private const val MANY = 12

/**
 * The dice of both sides. A phone has no height for the dice of both and the ships as well, so there only those thrown
 * last lie open, or those in the hand; the other side has a line. While hits are [taking] their toll, dice that would
 * hide the ships have one too.
 *
 * @param asked the side whose dice are to lie open whatever else is on the table, since they are in play now
 * @param shaken the side whose dice are in the hand
 * @param round what the table calls the present; older dice say when they were thrown
 * @param roll what is rolled at present; dice of another kind say so
 * @param highest what the dice of one side may take of the height; beyond it they scroll
 */
@Composable
internal fun Lanes(
    fight: Fight,
    salvos: Map<Side, Salvo?>,
    tumbles: Map<Side, Tumble>,
    asked: Side?,
    shaken: Side?,
    round: Int,
    roll: RollType,
    taking: Boolean,
    highest: Dp,
) {
    val open = when {
        LocalExpanded.current -> Side.entries

        else -> listOf(shaken ?: asked ?: fight.lastToRoll(salvos))
            .filterNot { taking && salvos.getValue(it)?.dice.orEmpty().size > MANY && tumbles.getValue(it).settled }
    }
    BothSides(gap = 8.dp) { side, modifier ->
        val salvo = salvos.getValue(side)
        val tumble = tumbles.getValue(side)
        val waiting = fight.dice(side)
        Surface(
            modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                val result = if (salvo == null) fight.toCome(side) else hitsText(salvo.hits).takeIf { tumble.settled }
                val changes = fight.changesToHits(side).takeIf { salvo != null && tumble.settled }
                Title(
                    side,
                    listOfNotNull(
                        salvo?.origin(round, roll)?.let { "from $it" },
                        changes.takeIf { side !in open },
                    ).joinToString(" · "),
                    result.takeIf { side !in open },
                )
                if (side in open) {
                    val scroll = rememberScrollState()
                    // The hits stand below the dice.
                    LaunchedEffect(tumble.settled, salvo) { if (tumble.settled) scroll.scrollTo(scroll.maxValue) }
                    Box(Modifier.heightIn(max = highest).verticalScroll(scroll)) {
                        DiceLane(waiting, salvo, tumble, shaken == side, changes = changes)
                    }
                }
            }
        }
    }
}

/** Whose dice came down last, or before any has whoever begins. */
internal fun Fight.lastToRoll(salvos: Map<Side, Salvo?>): Side = Side.entries.lastOrNull { salvos.getValue(it) != null }
    ?: Side.entries.firstOrNull { dice(it).isNotEmpty() } ?: Side.Attacker

/** What [side] has to roll. Not every side has a barrage. */
internal fun Fight.toCome(side: Side): String {
    val count = dice(side).size
    return if (count == 0 && rollType == RollType.AntiFighterBarrage) "no barrage" else dice(count)
}

/** Where dice are from that are not of this [round] and [roll]. */
internal fun Salvo.origin(round: Int, roll: RollType): String? = when {
    this.round != round -> "round ${this.round}"
    this.roll != roll -> "the barrage"
    else -> null
}

@Composable
private fun Title(side: Side, note: String, result: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val type = MaterialTheme.typography
        Text(side.label, Modifier.weight(1f), style = type.titleMedium)
        if (note.isNotEmpty()) {
            Text(note, color = MaterialTheme.colorScheme.dim, style = type.bodyMedium)
        }
        if (result != null) Text(result, style = type.titleLarge)
    }
