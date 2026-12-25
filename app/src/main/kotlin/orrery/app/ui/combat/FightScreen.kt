package orrery.app.ui.combat

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.ActsInBar
import orrery.app.ui.design.BarStep
import orrery.app.ui.design.DockScope
import orrery.app.ui.design.HANDOVER_MILLIS
import orrery.app.ui.design.HintOrAbove
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.StepInBar
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.dim
import orrery.app.ui.design.grouped
import orrery.app.ui.design.isTextLarge
import orrery.app.ui.design.rememberGuard
import orrery.app.ui.design.sideMargin
import orrery.catalog.Catalog
import orrery.catalog.RollType
import orrery.combat.Aftermath
import orrery.combat.Battlefield
import orrery.combat.Course
import orrery.combat.Fight
import orrery.combat.FightCommand
import orrery.combat.FightStep
import orrery.combat.Invasion
import orrery.combat.Losses
import orrery.combat.Moment
import orrery.combat.Play
import orrery.combat.Side
import orrery.combat.acceptsChoice
import orrery.combat.advice
import orrery.combat.announcing
import orrery.combat.canPlay
import orrery.combat.choosable
import orrery.combat.choosing
import orrery.combat.combatFactions
import orrery.combat.directHitOn
import orrery.combat.firedFromBeside
import orrery.combat.invasion
import orrery.combat.isOptional
import orrery.combat.rolling
import orrery.combat.room
import orrery.combat.suggestedChoice
import orrery.combat.taking
import orrery.game.log.GameState

/**
 * The hits half placed on the battle screen, for while something else lies over it, or Android has killed the app behind
 * it. They are of one decision, and gone with it.
 */
class Placement {
    private var held: Pair<Any?, Losing>? = null

    internal fun of(asked: Any?): Losing? = held?.takeIf { mark(it.first) == mark(asked) }?.second

    internal fun keep(asked: Any?, losing: Losing) {
        held = asked to losing
    }

    /** The battle is at [course] now, also where its screen is not there to see that. */
    fun follow(course: Course?) {
        if (of(course?.now?.asked()) == null) held = null
    }

    /** Of a process that was killed, only the [mark] of what was asked is left. */
    private fun mark(asked: Any?): Int = asked as? Int ?: markOf(asked)

    /** Writes down what is held, and reads it back into this one. */
    internal val saver = Saver<Placement, Any>(
        save = {
            held?.takeIf { it.first != null }?.let { (asked, losing) ->
                val (sustained, destroyed) = losing.losses
                arrayListOf(mark(asked), losing.left, ArrayList(sustained), ArrayList(destroyed))
            }
        },
        restore = { saved ->
            val (asked, left, sustained, destroyed) = saved as List<*>
            val losses = Losses(numbers(sustained), numbers(destroyed))
            held = asked to Losing(losses, left as Int)
            this
        },
    )
}

/** [placement], whose hits come back after the app was killed in the background. */
@Composable
fun keptAfterKill(placement: Placement): Placement = rememberSaveable(saver = placement.saver) { placement }

/**
 * A battle in space or for a planet, played out by the two who fight it. Outside a game [onBack] leads away from a bar of its own; in a
 * [game] the frame has that bar. [onOdds] leads to what is likely, for who wants to know.
 *
 * @param seed what the dice of another battle come from
 * @param live false where it can only be looked at and left: the device that orders the battle cannot be reached, or
 *   somebody else has put it away
 * @param note one line on that, or on who else sees the battle
 * @param onCard as [onCourse], for a card: false where it came too late to count
 */
@Composable
fun FightScreen(
    catalog: Catalog,
    course: Course,
    onCourse: (Course) -> Unit,
    seed: () -> Long,
    onDone: () -> Unit,
    onBack: (() -> Unit)? = null,
    game: GameState? = null,
    live: Boolean = true,
    note: String? = null,
    onCard: (Course) -> Boolean = {
        onCourse(it)
        true
    },
    onOdds: (() -> Unit)? = null,
    onInvade: ((Invasion) -> Unit)? = null,
    invasion: Invasion? = null,
    placement: Placement = keptAfterKill(remember { Placement() }),
) {
    val again = { onCourse(course.again(seed())) }
    var logOpen by rememberKept(course.now, write = { it }, read = { it as Boolean }) { false }
    val stepBack = { onCourse(course.stepBack()) }
    // In a game the step back stands in the undo bar, below; outside one there is no bar.
    val acts = listOfNotNull(
        MenuAct("Step back", run = stepBack).takeIf { onBack != null && live && course.canStepBack },
        MenuAct("Cards played") { logOpen = true }.takeIf { live && course.now.plays.any { it.isCard } },
        MenuAct("Start over", run = again).takeIf { live && course.now.salvos.isNotEmpty() },
        onOdds?.let { MenuAct("Odds", run = it) },
    )
    // Within the window, which says how large things to tap are.
    val log = @Composable {
        if (logOpen && live) PlaysSheet(catalog, course, { onCourse(course.act(it)) }, { logOpen = false })
    }
    if (onBack == null) {
        ActsInBar(acts)
        StepInBar(BarStep(course.lastStep().takeIf { live }, stepBack))
        log()
        Battle(catalog, course, onCourse, onCard, again, onDone, onInvade, invasion, game, live, note, placement)
    } else {
        Window {
            Column(Modifier.safeDrawingPadding()) {
                TopBar("Battle", onBack, actions = acts)
                log()
                Battle(
                    catalog, course, onCourse, onCard, again, onDone, onInvade, invasion, game, live, note, placement,
                )
            }
        }
    }
}

/** The way on from a space battle to the invasion. */
private const val INVADE = "Invade a planet"
private const val ONWARD = "Next planet"

/** What the dice of a side must leave of the height, for what stands above them and for the dock. */
private val Reserved = 340.dp

/** From this width on a low window has the dice beside the ships. */
private val BesideWidth = 480.dp

/** The screen under its bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Battle(
    catalog: Catalog,
    course: Course,
    onCourse: (Course) -> Unit,
    onCard: (Course) -> Boolean,
    onAgain: () -> Unit,
    onDone: () -> Unit,
    onInvade: ((Invasion) -> Unit)?,
    underWay: Invasion?,
    game: GameState?,
    live: Boolean,
    note: String?,
    placement: Placement,
) {
    val matchup = course.now.matchup
    CompositionLocalProvider(LocalDuelists provides remember(game, matchup) { game.duelists(matchup) }) {
        Table(catalog, course, onCourse, onCard, onAgain, onDone, onInvade, underWay, game, live, note, placement)
    }
}

@Composable
private fun Table(
    catalog: Catalog,
    course: Course,
    onCourse: (Course) -> Unit,
    onCard: (Course) -> Boolean,
    onAgain: () -> Unit,
    onDone: () -> Unit,
    onInvade: ((Invasion) -> Unit)?,
    underWay: Invasion?,
    game: GameState?,
    live: Boolean,
    note: String?,
    placement: Placement,
) = BoxWithConstraints {
    // However many dice there are, they leave the dock its place.
    val highest = (maxHeight - Reserved).coerceAtLeast(0.dp)
    val sideways = LocalLow.current && maxWidth >= BesideWidth
    val fight = course.now
    // A card that is given its name changes nothing on the table, and neither do dice that no ship rolls.
    val table = remember(fight) {
        fight.copy(
            plays = fight.plays.filter { it.play !is Play.FreeRoll }.map { it.copy(card = null) },
            moment = 0,
        )
    }
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    // The dice of the last round are taken up with the first touch, and do not lie down again.
    var takenUp by remember(table) { mutableStateOf(false) }
    LaunchedEffect(held, table) { if (held && fight.isBeforeRolls) takenUp = true }
    val salvos = Side.entries.associateWith { side -> course.salvo(side).takeIf { !takenUp } }
    val played = remember(course) { course.played() }
    val tumbles = salvos.mapValues { (side, salvo) ->
        val again = (played?.play as? Play.Reroll)?.takeIf { it.on == side }?.dice.orEmpty()
        rememberTumble(salvo, animated = !course.fast && course.forward, again, fight.plays.size)
    }
    val cardDice = remember(played) { played?.cardDice }
    val cardTumble = rememberCardTumble(cardDice, animated = !course.fast && course.forward)
    val moment = course.moment(rolling = Side.entries.firstOrNull { !tumbles.getValue(it).settled })
    val duelists = LocalDuelists.current
    val shaken = (moment as? Moment.Ready)?.side.takeIf { held }
    val told = remember(course) { course.told() }.takeIf { moment !is Moment.Rolling }
    // Ships that are lost, come back or go would give away what the dice will show.
    val shown = if (moment is Moment.Rolling) remember(course) { course.beforeNames().stepBack().now } else fight
    // What the other side does meanwhile, perhaps on a device of its own, takes nothing away that is chosen here.
    val asked = fight.asked()
    // Where a tap comes back because the other side was faster, the hits are still placed as they were taken.
    var taken by remember { mutableStateOf<Pair<Any?, Losing>?>(null) }
    var losing by remember(asked) {
        mutableStateOf(taken?.takeIf { it.first == asked }?.second ?: placement.of(asked) ?: fight.toLose())
    }
    SideEffect { placement.keep(asked, losing) }
    // What was suggested is looked at before it is taken.
    var sought by remember(asked) { mutableStateOf<Int?>(null) }
    var chosen by remember(asked) { mutableStateOf(emptySet<Int>()) }
    var playing by rememberKept(fight, write = { it }, read = { it as Boolean }) { false }
    var player by rememberKept(
        fight.stage(),
        fight.stage(),
        write = { it?.name.orEmpty() },
        read = { name -> Side.entries.firstOrNull { it.name == name } },
    ) { null }
    val canPlay = live && fight.canPlay
    LaunchedEffect(canPlay) { if (!canPlay) playing = false }
    // The next button stands where this one was, also when the dice come to lie: a double tap must not press both.
    // Shorter than elsewhere: "Show all" answers a second tap, and a step back takes nothing from anybody.
    val busy = rememberGuard(course to (moment is Moment.Rolling), HANDOVER_MILLIS)
    val onFast = { fast: Boolean -> onCourse(course.inFast(fast)) }
    // By what lies on the table alone, so it tells nothing of any hand. As in the sheet, an immune ship is no target.
    val directHit = moment is Moment.Ready && fight.isBeforeRolls &&
        Side.entries.any { side -> fight.directHitOn(side).any { !it.immune } }
    // A low window has no height for the words on Direct Hit and those on shaking the dice, which every round says.
    val awaited = hint(course, moment, losing, chosen, duelists).takeUnless { directHit && live && LocalLow.current }
    val hint = if (live || moment is Moment.Rolling) {
        awaited
    } else {
        listOfNotNull(awaited.takeIf { moment !is Moment.Ready }, note)
            .joinToString("\n").ifEmpty { null }
    }
    val retreat = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    // The way to it, for who thinks of it: below the ships it is out of sight. A low and narrow dock has no width.
    val leads = live && moment.canAnnounce(fight) && (!LocalLow.current || sideways)
    val ground = remember(fight, underWay) { fight.invasion(catalog, underWay) }
    val invade: (() -> Unit)? = if (live && onInvade != null && ground != null && moment is Moment.Over) {
        { onInvade(ground) }
    } else {
        null
    }
    val invading = if (fight.field == Battlefield.Space) INVADE else ONWARD
    // A low window has no height for a second button, but room on the line above it.
    val invadesAside = LocalLow.current && canPlay
    val aside: (@Composable () -> Unit)? = if (!canPlay) {
        null
    } else {
        {
            Column(horizontalAlignment = Alignment.End) {
                // Inset as the words of the acts under it are.
                if (directHit) {
                    Text(
                        "Direct Hit still possible",
                        Modifier.padding(end = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                // Large text in a narrow window leaves them no single line.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (invadesAside && invade != null) TextAction(invading, invade)
                    if (leads) {
                        TextAction("Retreat", { scope.launch { retreat.bringIntoView() } })
                    }
                    TextAction("Play a card", {
                        // Nobody plays on dice that have not been seen.
                        (tumbles.values + cardTumble).forEach { it.finish() }
                        playing = true
                    })
                }
            }
        }
    }

    val acts: @Composable DockScope.() -> Unit = {
        when (moment) {
            is Moment.Rolling -> Acts(null) {
                SecondaryButton("Show all", { tumbles.values.forEach { it.finish() } })
            }

            is Moment.Ready -> if (course.fast && !moment.roll.isOptional) {
                Acts(null) {
                    val isBarrage = moment.roll == RollType.AntiFighterBarrage
                    PrimaryButton(
                        if (isBarrage) "Roll the barrage" else "Fight round ${fight.round}",
                        { onCourse(course.rollRound()) },
                    )
                }
            } else {
                Acts(leaveOut(course, onCourse, moment)) {
                    ActButton(
                        "${duelists.name(moment.side)} rolls ${dice(fight.dice(moment.side).size, moment.roll)}",
                        { onCourse(course.act(fight.rolling(moment.due))) },
                        brass = concerns(moment.side, fight, game),
                        press = press,
                    )
                }
            }

            // Nothing to choose where the hits take all there is.
            is Moment.Hit -> Acts(
                if (moment.hits == fight.room(moment.side)) {
                    null
                } else {
                    {
                        SecondaryButton("Suggest", {
                            losing = Losing(fight.suggestion(), left = 0)
                            sought = fight.firstHit(losing)
                        })
                    }
                },
            ) {
                val take = {
                    taken = asked to losing
                    onCourse(course.act(fight.taking(moment.due, losing.losses)))
                }
                if (losing.isAgainstTheRules(fight)) {
                    SecondaryButton("Take ${hitsText(moment.hits)} anyway", take)
                } else {
                    ActButton(
                        "Take ${hitsText(moment.hits)}",
                        take,
                        brass = concerns(moment.side, fight, game),
                        enabled = fight.accepts(losing.losses),
                    )
                }
            }

            is Moment.Choose -> Acts({ SecondaryButton("Suggest", { chosen = fight.suggestedChoice() }) }) {
                ActButton(
                    moment.due.said(fight.field),
                    { onCourse(course.act(fight.choosing(moment.due, chosen))) },
                    brass = concerns(moment.due.side, fight, game),
                    enabled = fight.acceptsChoice(chosen),
                )
            }

            is Moment.Over -> {
                // Other dice lead nowhere else when it was over before any.
                val again = live && (fight.salvos.isNotEmpty() || course.canStepBack)
                // A line of its own: beside Done its words have no room.
                if (invade != null && !invadesAside) SecondaryButton(invading, invade, Modifier.fillMaxWidth())
                val other: (@Composable () -> Unit)? = if (again) {
                    { SecondaryButton("Fight again", onAgain) }
                } else {
                    null
                }
                Acts(other) { PrimaryButton("Done", onDone) }
            }
        }
    }
    // Nothing here leads on where the battle does not go on, but dice still come to rest, and an end is left behind.
    val dock = acts.takeIf { live || moment is Moment.Rolling || moment is Moment.Over }
    val ships = @Composable {
        val tiles = when (moment) {
            is Moment.Hit -> fight.losses(losing, sought) {
                losing = it
                sought = null
            }

            is Moment.Choose -> fight.choices(moment.due, chosen) { chosen = it }

            else -> null
        }.takeIf { live }
        BothFleets(catalog, shown, course, moment, onCourse, tiles, game, sideways, retreat, live)
        // Where nothing leads on it stands in the place of what does.
        if (live && note != null) Quiet(note)
    }
    // The battle changes nothing in the game, so it can be fought beside one that is only looked at: the dock leads.
    if (sideways) {
        Row {
            SidewaysArena(
                course,
                shown,
                moment,
                told,
                played?.dice,
                salvos,
                tumbles,
                shaken,
                onFast,
                cardTumble,
                Modifier.weight(1f).fillMaxHeight()
                    .padding(start = sideMargin(), top = 8.dp, end = 8.dp, bottom = 8.dp),
            )
            Box(Modifier.weight(1f)) {
                val line = @Composable { modifier: Modifier ->
                    if (aside != null || (!live && hint != null)) {
                        HintOrAbove(aside ?: {}, modifier.grouped()) {
                            when {
                                hint == null -> Unit
                                live -> Awaited(hint, moment.asked, fight, game)
                                else -> Text(hint, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Column {
                    // Large text leaves no height for a line that stays, so there it scrolls with the ships.
                    val pinned = !isTextLarge()
                    if (pinned) line(Modifier.padding(start = sideMargin(), end = 4.dp))
                    ActionPane(dock = dock, busy = busy, leads = true, edge = 0.dp) {
                        if (!pinned) line(Modifier)
                        ships()
                    }
                }
            }
        }
    } else {
        val arena = @Composable {
            Arena(course, moment, told, onFast, cardTumble) {
                Lanes(
                    fight = shown,
                    salvos = salvos,
                    tumbles = tumbles,
                    asked = played?.dice,
                    shaken = shaken,
                    round = course.round(moment),
                    roll = course.roll(moment),
                    taking = moment.asked != null,
                    changes = course::changesToHits,
                    highest = highest,
                )
            }
        }
        // Large text leaves the ships no height below the dice, so there the dice scroll with them.
        val pinned = !isTextLarge() || LocalExpanded.current
        val lanes = remember { BringIntoViewRequester() }
        // Also when they are rolled: whoever did that may have scrolled to the ships.
        LaunchedEffect(moment.asked == null, moment is Moment.Rolling) {
            if (moment.asked == null) lanes.bringIntoView()
        }
        ActionPane(
            dock = dock,
            hint = hint,
            busy = busy,
            head = arena.takeIf { pinned },
            leads = true,
            aside = aside,
        ) {
            if (!pinned) Box(Modifier.bringIntoViewRequester(lanes)) { arena() }
            ships()
        }
    }
    if (playing && canPlay) {
        val onPlay = { play: FightCommand.Play ->
            val after = course.act(play)
            // One that does nothing, or comes too late, leaves it open.
            if (onCard(after) && after !== course) playing = false
        }
        CardSheet(catalog, fight, game, player, { player = it }, onPlay, { playing = false })
    }
}

/** What the owner of ships has to say about them now: while it is the same, so is what they have said of it. */
private fun Fight.asked(): Any? = when (val due = step) {
    is FightStep.TakeHits -> listOf(seed, round, due, squads(due.side), room(due.side))
    is FightStep.Choose -> listOf(seed, round, due, choosable())
    else -> null
}

/** What is due, however many hits it has come to: while it is the same, so is who was said to play a card. */
private fun Fight.stage(): Any = listOf(seed, round, (step as? FightStep.TakeHits)?.side ?: step)

/** What leads on. It is not brass where somebody else's player has to do it on a device of their own. */
@Composable
private fun ActButton(
    text: String,
    onClick: () -> Unit,
    brass: Boolean,
    enabled: Boolean = true,
    press: MutableInteractionSource? = null,
) = if (brass) {
    PrimaryButton(text, onClick, enabled = enabled, interactionSource = press)
} else {
    SecondaryButton(text, onClick, enabled = enabled, interactionSource = press)
}

private fun Losing.isAgainstTheRules(fight: Fight) = fight.accepts(losses) && fight.advice(losses).isNotEmpty()

/** What the dock waits for. */
private fun hint(course: Course, moment: Moment, losing: Losing, chosen: Set<Int>, duelists: Duelists): String? =
    when (moment) {
        is Moment.Ready -> if (course.fast) null else "Hold the button to shake the dice"

        is Moment.Rolling -> "${duelists.name(moment.side)} rolls"

        is Moment.Hit -> "${duelists.inFull(moment.side)}: " + when {
            losing.isAgainstTheRules(course.now) -> course.now.advice(losing.losses).joinToString(" ") {
                it.text(course.now.field)
            }

            // Nothing to change where they take all there is, and one hit follows the finger.
            losing.left == 0 && (moment.hits == 1 || moment.hits == course.now.room(moment.side)) -> "all hits placed"

            losing.left == 0 -> "all hits placed. Tap a chosen ${course.now.field.pieces(1)} to free it"

            // Ships that could have sustained were given up.
            course.now.accepts(
                losing.losses,
            ) -> "every ${course.now.field.pieces(1)} lost, ${hitsText(losing.left)} left over"

            else -> "${hitsText(losing.left)} to take" +
                when (val ships = moment.due.nonFighter) {
                    0 -> ""
                    moment.hits -> ", on other ships than fighters"
                    else -> ", $ships of ${moment.hits} on other ships than fighters"
                }
        }

        is Moment.Choose -> course.now.asks(moment.due, chosen)

        is Moment.Over -> null
    }

/** The hint where the dock has no width for it: right above the ships it is about, those of [side], as their title. */
@Composable
private fun Awaited(hint: String, side: Side?, fight: Fight, game: GameState?) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val type = MaterialTheme.typography
        val style = if (side == null) type.bodyMedium else type.titleMedium
        val player = side?.let { game?.playerOf(fight.matchup.party(it)) }
        if (player != null) SeatGlyph(player.color, Modifier.size(20.dp))
        Text(
            hint,
            if (side == null) Modifier else Modifier.semantics { heading() },
            // No higher than what stands beside it, even in large text: the ships need the height.
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize),
            maxLines = 2,
            style = style.copy(lineHeight = 1.2.em),
        )
    }

/** The ships of both sides, who retreats, and what is for the odds only. */
@Composable
private fun BothFleets(
    catalog: Catalog,
    fight: Fight,
    course: Course,
    moment: Moment,
    onCourse: (Course) -> Unit,
    tiles: ShipTiles?,
    game: GameState?,
    sideways: Boolean,
    retreat: BringIntoViewRequester,
    live: Boolean,
) {
    val names = remember(catalog) { catalog.combatFactions() }
    val first = when (moment) {
        is Moment.Hit -> moment.side
        is Moment.Choose -> moment.due.on
        else -> null
    }
    BothSides(gap = 24.dp, first) { side, modifier ->
        val party = fight.matchup.party(side)
        val taking = side == first
        Squads(
            fight = fight,
            side = side,
            faction = party.faction?.let(names::get),
            player = game?.playerOf(party),
            tiles = tiles.takeIf { taking },
            // What they carry matters only when some of it may have to go.
            cargo = fight.ending != null || (moment as? Moment.Choose)?.due?.effect == Aftermath.Capacity,
            guns = course.roll(moment).takeIf { fight.ending == null && it in firedFromBeside },
            modifier = modifier.intoView(taking),
            // The hint above says whose they are, unless another side chooses.
            title = side.label.takeUnless { sideways && taking && moment.asked == side },
        )
    }
    if (live && moment.canAnnounce(fight)) {
        Retreat(fight, Modifier.bringIntoViewRequester(retreat)) { onCourse(course.actInTurn(announcing(it))) }
    }
    val rounds = fight.matchup.rounds
    if (rounds != null) {
        Quiet("The battle goes on after round $rounds: to stop there is for the odds only.")
    }
}

@Composable
private fun Quiet(text: String) =
    Text(text, color = MaterialTheme.colorScheme.dim, style = MaterialTheme.typography.bodyMedium)

/** Who is lost is for the owner to say, so nothing is chosen for them, unless the hits take all there is. */
private fun Fight.toLose(): Losing {
    val due = step as? FightStep.TakeHits ?: return Losing(Losses(), left = 0)
    val all = due.hits == room(due.side)
    return if (all) Losing(suggestion(), left = 0) else Losing(Losses(), due.hits)
}

internal fun hitsText(hits: Int) = if (hits == 1) "1 hit" else "$hits hits"

internal fun dice(count: Int, roll: RollType = RollType.Combat): String {
    val kind = when (roll) {
        RollType.AntiFighterBarrage -> "barrage "
        RollType.SpaceCannon -> "cannon "
        RollType.Ambush -> "ambush "
        else -> ""
    }
    return when (count) {
        0 -> "no ${kind}dice"
        1 -> "1 ${kind}die"
        else -> "$count ${kind}dice"
    }
}

private fun Moment.canAnnounce(fight: Fight) = this is Moment.Ready && fight.canAnnounce

/** The side that has to say something about ships. */
private val Moment.asked: Side?
    get() = when (this) {
        is Moment.Hit -> side
        is Moment.Choose -> due.side
        else -> null
    }

/** Side by side where there is the width, else one under the other, with [first] on top. */
@Composable
internal fun BothSides(gap: Dp, first: Side? = null, content: @Composable (Side, Modifier) -> Unit) {
    if (LocalExpanded.current) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Side.entries.forEach { content(it, Modifier.weight(1f)) }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            Side.entries.sortedByDescending { it == first }.forEach { key(it) { content(it, Modifier) } }
        }
    }
}

/** Scrolls to the top of this when it is [asked]. */
@Composable
private fun Modifier.intoView(asked: Boolean): Modifier {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(asked) {
        if (asked) {
            // Once it stands where it is asked for.
            withFrameNanos {}
            place.bringIntoView(Rect(0f, 0f, 1f, 1f))
        }
    }
    return bringIntoViewRequester(place)
}

/** Who leaves after the round. What speaks against it is said first, with the way to do it all the same. */
@Composable
private fun Retreat(fight: Fight, modifier: Modifier, onAnnounce: (Side?) -> Unit) =
    Section("Retreat after this round", modifier) {
        var doubtful by remember(fight) { mutableStateOf<Side?>(null) }
        Padded {
            Segments(listOf(null, Side.Attacker, Side.Defender), fight.retreating, {
                it?.label ?: "Nobody"
            }, { leaver ->
                doubtful = leaver?.takeIf { fight.doubts(it).isNotEmpty() }
                if (doubtful == null) onAnnounce(leaver)
            })
            doubtful?.let { side ->
                val against = fight.doubts(side).joinToString(" ") { it.text(fight.field) }
                // It opens under what was tapped, which may be the last thing in sight.
                Box(Modifier.keptInSight(true)) { Doubt(against, { onAnnounce(side) }) { doubtful = null } }
            }
        }
    }

/** What speaks against the retreat of [side]. */
private fun Fight.doubts(side: Side) = announcing(side).flatMap { advice(it(this)) }
