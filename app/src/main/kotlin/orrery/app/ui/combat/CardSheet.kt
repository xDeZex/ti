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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalMine
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.Sheet
import orrery.app.ui.design.SwitchRow
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.ToggleChip
import orrery.app.ui.design.dim
import orrery.app.ui.design.tappable
import orrery.app.ui.design.tile
import orrery.app.ui.design.touchTarget
import orrery.catalog.Catalog
import orrery.catalog.RollType
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.DIRECT_HIT
import orrery.combat.DirectHitTarget
import orrery.combat.Ending
import orrery.combat.Fight
import orrery.combat.FightAdvice
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Play
import orrery.combat.Reply
import orrery.combat.Rollers
import orrery.combat.Salvo
import orrery.combat.Side
import orrery.combat.advice
import orrery.combat.arrivals
import orrery.combat.canAddHits
import orrery.combat.cancellable
import orrery.combat.changeable
import orrery.combat.directHitOn
import orrery.combat.enemy
import orrery.combat.fits
import orrery.combat.isBetweenRounds
import orrery.combat.isOpening
import orrery.combat.isOptional
import orrery.combat.playing
import orrery.combat.rollOfHits
import orrery.combat.rollType
import orrery.game.Seat
import orrery.game.log.GameState

/**
 * What a card can do to the battle, for whatever the app does not play by itself. Everything that can be done stands
 * here at any moment; only the order goes by what lies on the table for all to see, and never by who may hold what. A
 * tap plays it at once, since a step back undoes it; only dice and ships are chosen first, one of the two at a time.
 * The battle may go on under it, by the other side's device: then it stays, but what was chosen could be something else.
 *
 * @param set who plays, as it was set before; null for the sheet to guess
 */
@Composable
internal fun CardSheet(
    catalog: Catalog,
    fight: Fight,
    game: GameState?,
    set: Side?,
    onSet: (Side) -> Unit,
    onPlay: (FightCommand.Play) -> Unit,
    onClose: () -> Unit,
) {
    val mine = LocalMine.current
    var by by remember { mutableStateOf(set ?: game?.sideOf(fight.matchup, mine) ?: fight.likelyPlayer()) }
    SideEffect { onSet(by) }
    var chosen by rememberKept(
        fight,
        fight,
        write = { savedSide(it.on, it.dice) },
        read = { ofSide(it, Play::Reroll) },
    ) { Play.Reroll(by, emptySet()) }
    var picked by rememberKept(
        fight,
        fight,
        write = { savedSide(it.on, it.ships) },
        read = { ofSide(it, ::Picked) },
    ) { Picked(by) }
    var advised by remember(fight) { mutableStateOf<FightCommand.Play?>(null) }
    val play = { play: Play ->
        val command = fight.playing(by, play)
        if (fight.advice(command).isEmpty()) onPlay(command) else advised = command
    }
    val doubtful = advised
    Sheet(
        "Play a card",
        onClose,
        act = when {
            doubtful != null -> ({ Doubt(fight.against(doubtful), { onPlay(doubtful) }) { advised = null } })
            chosen.dice.isNotEmpty() -> ({ DiceActs(chosen, play) })
            picked.ships.isNotEmpty() -> ({ ShipActs(fight, picked, play) })
            else -> null
        },
        long = true,
        head = {
            PlayedBy(Side.entries.associateWith { game?.playerOf(fight.matchup.party(it)) }, by) {
                by = it
                advised = null
            }
        },
    ) {
        Text(
            listOfNotNull(fight.stillCounts(), "A card that does two things is played as two, one after the other.")
                .joinToString(" "),
            color = MaterialTheme.colorScheme.dim,
            style = MaterialTheme.typography.bodyMedium,
        )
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
            picked = Picked(by)
            advised = null
        }
        if (!rollsFirst) rolls()
        ShipsByHand(fight, by, picked) {
            picked = it
            chosen = Play.Reroll(by, emptySet())
            advised = null
        }
        Arrivals(fight.field, by, remember(fight, by) { catalog.arrivals(fight, by) }, play)
        RollForCard(by, play)
        Endings(fight, by, play)
    }
}

/** Who plays the card, by side and by the name of the player in [seats] where that is known. */
@Composable
private fun PlayedBy(seats: Map<Side, Seat?>, by: Side, onBy: (Side) -> Unit) = FlowRow(
    Modifier.fillMaxWidth(),
    Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text("Played by", Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
    Segments(
        Side.entries,
        by,
        { side -> listOfNotNull(seats[side]?.name, side.label).joinToString("\n") },
        onBy,
        leading = { side -> seats[side]?.let { SeatGlyph(it.color, Modifier.size(20.dp)) } },
    )
}

/** Which cards the moment is for, where a player could think that it has passed. It is the same for every table. */
private fun Fight.stillCounts(): String? = when {
    ending is Ending.NoCombat -> null

    ending != null -> "The battle is over, but cards for the end of round $round still count."

    isBetweenRounds -> "Cards for the end of round ${round - 1} and for the start of round $round both count now."

    step is FightStep.Roll && salvos.none { !it.roll.isOptional } && !isOpening(rollType) ->
        "Cards for the start of the battle count now."

    else -> null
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

/** What speaks against [command]. A ship it is about is named, since nothing behind the sheet marks it. */
private fun Fight.against(command: FightCommand.Play): String = advice(command).joinToString(" ") { one ->
    val play = command.play
    if (one == FightAdvice.ImmuneToDirectHit && play is Play.DirectHit) {
        val squad = squads(play.on).first { squad -> squad.ships.any { it.id == play.ship } }
        val ship = squad.ships.first { it.id == play.ship }
        "$DIRECT_HIT cannot destroy ${play.on.the}'s ${squad.nameOf(ship)}."
    } else {
        one.text(field)
    }
}

/** What speaks against it, with the way to do it all the same. */
@Composable
internal fun Doubt(against: String, onAnyway: () -> Unit, onCancel: () -> Unit) = FlowRow(
    Modifier.fillMaxWidth(),
    Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(against, style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextAction("Cancel", onCancel)
        SecondaryButton("Anyway", onAnyway)
    }
}

/** What can be done to the [chosen] dice; an amount goes on one of them alone. */
@Composable
private fun DiceActs(chosen: Play.Reroll, onPlay: (Play) -> Unit) {
    val again = @Composable { modifier: Modifier ->
        val whose = "${chosen.on.the}'s dice"
        PrimaryButton("Roll ${chosen.dice.size} of $whose again", { onPlay(chosen) }, modifier)
    }
    val one = chosen.dice.singleOrNull()
    if (one == null) {
        again(Modifier.fillMaxWidth())
        return
    }
    // Where the height is short there is width for both.
    FlowRow(
        Modifier.fillMaxWidth(),
        Arrangement.SpaceBetween,
        Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("On this die", Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
        Keys("On this die", Changes.map(::signed)) { onPlay(Play.ChangeDie(chosen.on, one, Changes[it])) }
        again(if (LocalLow.current) Modifier.padding(start = 16.dp) else Modifier.fillMaxWidth())
    }
}

/** What a card puts on dice. */
private val Changes = listOf(1, 2, 3, -1)

@Composable
private fun DirectHits(fight: Fight, on: Side, targets: List<DirectHitTarget>, onPlay: (Play) -> Unit) =
    Section(DIRECT_HIT) {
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
    when {
        fight.rollOfHits == RollType.SpaceCannon -> "Hits of the space cannon"
        fight.rollOfHits == RollType.Bombardment -> "Hits of the bombardment"
        fight.rollType == RollType.Ambush && fight.step is FightStep.TakeHits -> "Hits of the ambush"
        else -> "Hits"
    },
) {
    var shipsFirst by remember { mutableStateOf(false) }
    val most = fight.cancellable(by)
    if (most == 0) {
        ListRow("No hits on ${by.the} to cancel", null)
    } else {
        val some = listOf(1, 2, 3).filter { it < most }
        // Those that are owed now go first.
        val past = fight.past().takeIf { fight.steps.none { it is FightStep.TakeHits && it.side == by } }
        val which = past?.let { " of $it" }.orEmpty()
        Amounts(
            "Cancel hits$which on ${by.the}",
            (some + most).map {
                if (it == most &&
                    it > 1
                ) {
                    "All $it"
                } else {
                    "$it"
                }
            },
        ) {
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
private fun Rolls(fight: Fight, by: Side, onPlay: (Play) -> Unit) {
    // Without cannon or a barrage of its own it can still have a card for the round.
    val roll = fight.rollType.takeIf {
        fight.fits(Play.Bonus(by, 1, setOf(it))) && (fight.waiting(by).isNotEmpty() || fight.changeable(by) != null)
    } ?: RollType.Combat
    Section(if (roll == RollType.Combat) "Rolls in round ${fight.round}" else roll.rolls().capital()) {
        key(roll) { Bonuses(fight, by, roll, onPlay) }
    }
}

@Composable
private fun Bonuses(fight: Fight, by: Side, roll: RollType, onPlay: (Play) -> Unit) {
    val isOnce = roll != RollType.Combat
    val kinds = fight.toRoll(by, roll).map { it.card.type }.distinct()
    var only by remember(by) { mutableStateOf<UnitType?>(null) }
    var lasting by remember { mutableStateOf(false) }
    val rolls = roll.rolls()
    val whose = only?.let { "${by.the}'s ${it.within} $rolls" } ?: "${by.the}'s $rolls"
    Amounts("On $whose", Changes.map(::signed)) {
        val ships = only?.let(Rollers::OfType) ?: Rollers.All
        onPlay(Play.Bonus(by, Changes[it], setOf(roll), ships, wholeBattle = lasting && !isOnce))
    }
    if (kinds.size > 1) {
        Padded {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToggleChip(
                    if (roll ==
                        RollType.SpaceCannon
                    ) {
                        "All cannon"
                    } else {
                        "All ${fight.field.pieces(2)}"
                    },
                    only == null,
                ) { only = null }
                kinds.forEach { kind -> ToggleChip(kind.label, only == kind) { only = kind } }
            }
        }
    }
    // A barrage comes once, and so do cannon.
    if (!isOnce) SwitchRow("In every later round too", lasting, { lasting = it })
}

/** What the dice on the table were for, and so the hits, when that is over: a change to them leads back to it. */
private fun Fight.past(): String? =
    Side.entries.firstNotNullOfOrNull(::changeable)?.let { if (ending == null) it.origin(round, rollType) else null }

/** The dice on the table that can still change, those of whoever plays first. Those of one side are chosen at a time. */
@Composable
private fun Dice(fight: Fight, by: Side, chosen: Play.Reroll, onChoose: (Play.Reroll) -> Unit) {
    val lying = listOf(by, by.enemy).mapNotNull(fight::changeable)
    if (lying.isEmpty()) {
        Section("Dice to change") { ListRow("No dice lie on the table", null) }
    }
    lying.forEach { salvo ->
        val on = salvo.side
        Section("${on.label}: dice${fight.past()?.let { " of $it" }.orEmpty()} to change") {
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
                        Modifier.keptInSight(on).tappable()
                            .tile(on)
                            .selectable(on, role = Role.Checkbox) { onTap(die.place) }
                            .semantics {
                                val plus = if (rolled.plus == 0) "" else " ${signed(rolled.plus)}"
                                val result = when (rolled.worth) {
                                    0 -> "miss"
                                    1 -> "hit"
                                    else -> hitsText(rolled.worth)
                                }
                                contentDescription =
                                    "${salvo.side.label} ${group.name} die ${index + 1}: ${rolled.face}$plus, $result"
                            }
                            .padding(4.dp),
                        Alignment.Center,
                    ) {
                        Box(
                            // What it shows is its label.
                            Modifier.size(40.dp).semantics { text = AnnotatedString("${rolled.face}") }
                                .die(numerals, colors, rolled) {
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
    Keys(label, amounts, onTap)
}

@Composable
private fun Keys(label: String, amounts: List<String>, onTap: (Int) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val target = touchTarget()
        amounts.forEachIndexed { index, amount ->
            val wide = if (amount.length > 2) target * 3 / 2 else target
            Key(amount, { onTap(index) }, Modifier.height(target).widthIn(min = wide), description = "$label: $amount")
        }
    }
