package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Key
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.tappable
import orrery.app.ui.design.tile
import orrery.app.ui.design.touchTarget
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.DirectHitTarget
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.Reply
import orrery.combat.Rollers
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.advice
import orrery.combat.canAddHits
import orrery.combat.cancellable
import orrery.combat.changeable
import orrery.combat.directHitOn

/**
 * What a card can do to the battle, for whatever the app does not play by itself. Everything that can be done stands
 * here at any moment; only the order goes by what lies on the table for all to see, and never by who may hold what. A
 * tap plays it at once, since a step back undoes it; only dice are chosen first.
 */
@Composable
internal fun CardSheet(fight: Fight, onPlay: (FightCommand.Play) -> Unit, onClose: () -> Unit) {
    var by by remember { mutableStateOf(fight.likelyPlayer()) }
    var chosen by remember { mutableStateOf(Play.Reroll(by, emptySet())) }
    var advised by remember { mutableStateOf<FightCommand.Play?>(null) }
    val play = { play: Play ->
        val command = fight.playing(by, play)
        if (fight.advice(command).isEmpty()) onPlay(command) else advised = command
    }
    val doubtful = advised
    Sheet(
        "Play a card",
        onClose,
        act = when {
            doubtful != null -> ({ Doubt(fight, doubtful, { onPlay(doubtful) }) { advised = null } })

            chosen.dice.isNotEmpty() -> (
                {
                    PrimaryButton("Roll ${dice(chosen.dice.size)} again", { play(chosen) }, Modifier.fillMaxWidth())
                }
                )

            else -> null
        },
        long = true,
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Played by", Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
            Segments(Side.entries, by, { it.label }, {
                by = it
                advised = null
            })
        }
        val targets = fight.directHitOn(by.enemy)
        if (targets.isNotEmpty()) DirectHits(fight, by.enemy, targets, play)
        val rolls = @Composable { Rolls(fight, by, play) }
        val rollsFirst = fight.step is FightStep.Roll && fight.salvos.none {
            it.round == fight.round && it.roll == fight.rollType
        }
        if (rollsFirst) rolls()
        Hits(fight, by, play)
        Dice(fight, by, chosen) {
            chosen = it
            advised = null
        }
        if (!rollsFirst) rolls()
    }
}

/**
 * Whoever has the hits before them, or else could answer the last ships that sustained, or is about to roll. Only what
 * the sheet begins with: both can play at any time.
 */
private fun Fight.likelyPlayer(): Side = when (val next = step) {
    is FightStep.TakeHits -> next.side

    else -> {
        val answered = exchange.replies.filterIsInstance<Reply.Took>().lastOrNull { directHitOn(it.side).isNotEmpty() }
        answered?.side?.enemy ?: (next as? FightStep.Roll)?.side ?: Side.Attacker
    }
}

/** What speaks against it, with the way to do it all the same. */
@Composable
private fun Doubt(fight: Fight, command: FightCommand.Play, onAnyway: () -> Unit, onCancel: () -> Unit) = FlowRow(
    Modifier.fillMaxWidth(),
    Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(fight.advice(command).joinToString(" ") { it.text }, style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextAction("Cancel", onCancel)
        SecondaryButton("Anyway", onAnyway)
    }
}

@Composable
private fun DirectHits(fight: Fight, on: Side, targets: List<DirectHitTarget>, onPlay: (Play) -> Unit) =
    Section("Direct Hit") {
        targets.forEach { (card, ship) ->
            val squad = fight.squads(on).first { it.card == card && ship in it.ships }
            ListRow(
                "${on.label}: ${squad.nameOf(ship)}",
                { onPlay(Play.DirectHit(on, ship.id)) },
                support = "It has just sustained a hit",
            )
        }
    }

@Composable
private fun Hits(fight: Fight, by: Side, onPlay: (Play) -> Unit) = Section(
    "Hits" + fight.past()?.let {
        " of $it"
    }.orEmpty(),
) {
    var shipsFirst by remember { mutableStateOf(false) }
    val most = fight.cancellable(by)
    if (most == 0) {
        ListRow("No hits on ${by.the} to cancel", null)
    } else {
        val some = listOf(1, 2, 3).filter { it < most }
        Amounts("Cancel hits on ${by.the}", (some + most).map { if (it == most && it > 1) "All $it" else "$it" }) {
            onPlay(Play.CancelHits(by, (some + most)[it]))
        }
    }
    val on = by.enemy
    if (fight.canAddHits(on)) {
        Amounts("Add hits on ${on.the}", listOf("1", "2", "3")) {
            onPlay(Play.AddHits(on, it + 1, nonFighterFirst = shipsFirst))
        }
        val kinds = fight.standingSquads(on).map { it.card.type }
        // Otherwise it makes no difference.
        if (UnitType.Fighter in kinds && kinds.any { it != UnitType.Fighter }) {
            SwitchRow("Added hits are for other ships than fighters", shipsFirst, { shipsFirst = it })
        }
    }
}

@Composable
private fun Rolls(fight: Fight, by: Side, onPlay: (Play) -> Unit) = Section(
    if (fight.rollType == RollType.AntiFighterBarrage) "Barrage rolls" else "Rolls in round ${fight.round}",
) {
    val roll = fight.rollType
    val barrage = roll == RollType.AntiFighterBarrage
    val kinds = fight.toRoll(by, roll).map { it.card.type }.distinct()
    var only by remember(by) { mutableStateOf<UnitType?>(null) }
    var lasting by remember { mutableStateOf(false) }
    val amounts = listOf(1, 2, 3, -1)
    val rolls = if (barrage) "barrage rolls" else "rolls"
    val whose = only?.let { "${by.the}'s ${it.label.lowercase()} $rolls" } ?: "${by.the}'s $rolls"
    Amounts("On $whose", amounts.map(::signed)) {
        val ships = only?.let(Rollers::OfType) ?: Rollers.All
        onPlay(Play.Bonus(by, amounts[it], setOf(roll), ships, wholeBattle = lasting && !barrage))
    }
    if (kinds.size > 1) {
        Padded {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToggleChip("All ships", only == null) { only = null }
                kinds.forEach { kind -> ToggleChip(kind.label, only == kind) { only = kind } }
            }
        }
    }
    // A barrage comes once.
    if (!barrage) SwitchRow("In every later round too", lasting, { lasting = it })
}

/** What the dice on the table were for, and so the hits, when that is over: a change to them leads back to it. */
private fun Fight.past(): String? =
    Side.entries.firstNotNullOfOrNull(::changeable)?.let { if (ending == null) it.origin(round, rollType) else null }

/** The dice on the table that can still change, those of whoever plays first. Those of one side are chosen at a time. */
@Composable
private fun Dice(fight: Fight, by: Side, chosen: Play.Reroll, onChoose: (Play.Reroll) -> Unit) {
    val lying = listOf(by, by.enemy).mapNotNull(fight::changeable)
    if (lying.isEmpty()) {
        Section("Dice to roll again") { ListRow("No dice lie on the table", null) }
    }
    lying.forEach { salvo ->
        val on = salvo.side
        Section("${on.label}: dice${fight.past()?.let { " of $it" }.orEmpty()} to roll again") {
            Padded {
                Lying(salvo, if (chosen.on == on) chosen.dice else emptySet()) { place ->
                    val dice = if (chosen.on == on) chosen.dice else emptySet()
                    onChoose(Play.Reroll(on, if (place in dice) dice - place else dice + place))
                }
            }
        }
    }
}

/** Each die of [salvo] as a thing to tap. */
@Composable
private fun Lying(salvo: Salvo, chosen: Set<Int>, onTap: (Int) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    val colors = MaterialTheme.colorScheme
    val numerals = rememberDieNumerals(40.dp)
    grouped(salvo).forEach { group ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            GroupLabel(group)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                group.dice.forEachIndexed { index, die ->
                    val rolled = checkNotNull(die.rolled)
                    val on = die.place in chosen
                    Box(
                        Modifier.tappable()
                            .tile(on)
                            .selectable(on, role = Role.Checkbox) { onTap(die.place) }
                            .semantics {
                                val result = when (rolled.worth) {
                                    0 -> "miss"
                                    1 -> "hit"
                                    else -> hitsText(rolled.worth)
                                }
                                contentDescription =
                                    "${salvo.side.label} ${group.name} die ${index + 1}: ${rolled.face}, $result"
                            }
                            .padding(4.dp),
                        Alignment.Center,
                    ) {
                        Box(
                            // What it shows is its label.
                            Modifier.size(40.dp).semantics { text = AnnotatedString("${rolled.face}") }
                                .die(numerals, colors, rolled.worth, rolled.rerolled) {
                                    DiePose(rolled.face, landed = true)
                                },
                        )
                    }
                }
            }
        }
    }
}

/** One act in several sizes: a tap on one does it. What it does is said in full to those who do not see the [label]. */
@Composable
private fun Amounts(label: String, amounts: List<String>, onTap: (Int) -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.SpaceBetween,
    Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val target = touchTarget()
        amounts.forEachIndexed { index, amount ->
            val wide = if (amount.length > 2) target * 3 / 2 else target
            Key(amount, { onTap(index) }, Modifier.height(target).widthIn(min = wide), description = "$label: $amount")
        }
    }
}
