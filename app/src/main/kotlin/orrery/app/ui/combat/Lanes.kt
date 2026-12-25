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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.dim
import orrery.catalog.RollType
import orrery.catalog.UnitProfile
import orrery.combat.Fight
import orrery.combat.FightStep
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.rollType

/**
 * The dice of both sides. A phone has no height for the dice of both and the ships as well, so there only those thrown
 * last lie open, or those in the hand; the other side has a line. While hits are [taking] their toll they have one too,
 * since the ships are what is looked at then, unless the window is so high that both have room.
 *
 * @param asked the side whose dice are to lie open whatever else is on the table, since they are in play now
 * @param shaken the side whose dice are in the hand
 * @param round what the table calls the present; older dice say when they were thrown
 * @param roll what is rolled at present; dice of another kind say so
 * @param changes what was done to the hits of a side
 * @param highest what the dice of one side may take of the height: they get smaller to keep to it, and scroll where even
 *   the smallest do not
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
    changes: (Side) -> String?,
    highest: Dp,
) {
    val lying = if (LocalExpanded.current) Side.entries else listOf(shaken ?: asked ?: fight.lastToRoll(salvos))
    val folds = taking && (!LocalExpanded.current || highest < RoomForBoth) && tumbles.values.all { it.settled }
    val open = if (folds) lying.filter { salvos.getValue(it) == null } else lying
    val duelists = LocalDuelists.current
    BothSides(gap = 8.dp) { side, modifier ->
        val salvo = salvos.getValue(side)
        val tumble = tumbles.getValue(side)
        val waiting = fight.waiting(side)
        Surface(
            modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                val result = if (salvo == null) fight.toCome(side) else hitsText(salvo.hits).takeIf { tumble.settled }
                val change = changes(side).takeIf { salvo != null && tumble.settled }
                Title(
                    side,
                    listOfNotNull(
                        salvo?.origin(round, roll)?.let { "from $it" },
                        change.takeIf { side !in open },
                    ).joinToString(" · "),
                    result.takeIf { side !in open || (salvo == null && waiting.isEmpty()) },
                    // A lane that closes over the dice that just fell takes with it what would be read out.
                    news = salvo != null && tumble.settled && side == fight.lastToRoll(salvos),
                )
                if (side in open) {
                    val scroll = rememberScrollState()
                    // The hits stand below the dice.
                    LaunchedEffect(tumble.settled, salvo) { if (tumble.settled) scroll.scrollTo(scroll.maxValue) }
                    Box(Modifier.heightIn(max = highest).verticalScroll(scroll)) {
                        DiceLane(
                            waiting,
                            salvo,
                            tumble,
                            shaken == side,
                            owner = duelists.inFull(side),
                            tint = tintOf(side),
                            changes = change,
                            highest = highest,
                        )
                    }
                }
            }
        }
    }
}

/** With this much for the dice, the ships have room below them as well. */
private val RoomForBoth = 480.dp

/** Whose dice came down last, or before any has whoever begins. */
internal fun Fight.lastToRoll(salvos: Map<Side, Salvo?>): Side = Side.entries.lastOrNull { salvos.getValue(it) != null }
    ?: (step as? FightStep.Roll)?.side ?: Side.entries.firstOrNull { waiting(it).isNotEmpty() } ?: Side.Attacker

/** The dice [side] has for the roll that is in question, with what each needs. */
internal fun Fight.waiting(side: Side): List<Pair<UnitProfile, Int>> =
    toRoll(side, rollType).map { it.card to it.needs }

/** What [side] has to roll. Not every side has a barrage or space cannon. */
internal fun Fight.toCome(side: Side): String {
    val count = waiting(side).size
    val none = when (rollType) {
        RollType.AntiFighterBarrage -> "no barrage".takeIf { count == 0 }
        RollType.SpaceCannon -> withoutCannonDice(side)
        RollType.Bombardment -> withoutBombardment(side)
        RollType.Ambush -> withoutAmbush(side)
        else -> null
    }
    return none ?: dice(count)
}

/** Where dice are from that are not of this [round] and [roll]. */
internal fun Salvo.origin(round: Int, roll: RollType): String? = when {
    this.round != round -> "round ${this.round}"
    this.roll == roll -> null
    this.roll == RollType.SpaceCannon -> "the space cannon"
    this.roll == RollType.Bombardment -> "the bombardment"
    this.roll == RollType.Ambush -> "the ambush"
    this.roll == RollType.AntiFighterBarrage -> "the barrage"
    else -> null
}

/** The [result], where it stands here, is read out while it is [news]. */
@Composable
private fun Title(side: Side, note: String, result: String?, news: Boolean) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        val type = MaterialTheme.typography
        val duelists = LocalDuelists.current
        OfSide(side, duelists.name(side), type.titleMedium, Modifier.weight(1f))
        if (note.isNotEmpty()) {
            Text(note, Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.dim, style = type.bodyMedium)
        }
        // There from the start, since only what changes is read out, not what comes.
        Text(
            result.orEmpty(),
            Modifier.padding(start = if (result == null) 0.dp else 8.dp).semantics {
                if (result != null) contentDescription = "${duelists.inFull(side)}: $result"
                if (news) liveRegion = LiveRegionMode.Polite
            },
            style = if (result == null) type.titleMedium else type.titleLarge,
        )
    }
