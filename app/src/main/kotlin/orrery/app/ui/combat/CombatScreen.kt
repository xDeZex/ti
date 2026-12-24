package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import orrery.app.ui.design.ActsInBar
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalRail
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.Segments
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.dim
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.catalog.Catalog
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Odds
import orrery.combat.Side
import orrery.combat.fight
import orrery.game.log.GameState

/** One calculation at a time. One that is overtaken before it starts never runs. */
private val oneAtATime = Dispatchers.Default.limitedParallelism(1)

/** R18 of docs/UX.md: a wider column parts a label from its control. */
private val PaneWidth = 640.dp

/**
 * The odds stay in view; the sides, their units and what modifies them scroll. Outside a game [onBack] leads away
 * from a bar of its own. In a game the frame has that bar.
 * With a [game], a side can be given to one of its seats. Where the two can fight it out in space, [onFight] begins that.
 * [onBattle] leads back to the [battle] that was left here; [elsewhere] says that there is one somewhere else, and
 * [unreadable] that there is one here that cannot be shown. One can be begun where battles are [live]. [note] is one line
 * on how they are shared, for where there is a battle or could be one. [lastBattle] is the one that another took the
 * place of or that Done put away, which [onBringBack] has again. The odds are worked out on [worker].
 */
@Composable
fun CombatScreen(
    catalog: Catalog,
    matchup: Matchup,
    onChange: (Matchup) -> Unit,
    onBack: (() -> Unit)? = null,
    game: GameState? = null,
    battle: Course? = null,
    elsewhere: Boolean = false,
    unreadable: Boolean = false,
    live: Boolean = true,
    note: String? = null,
    lastBattle: Course? = null,
    worker: CoroutineDispatcher = oneAtATime,
    onBringBack: () -> Unit = {},
    onBattle: () -> Unit = {},
    onFight: () -> Unit = {},
) {
    // The fleets as they were before "Clear", until the next change.
    var cleared by remember { mutableStateOf<Matchup?>(null) }
    val change = { next: Matchup ->
        cleared = null
        onChange(next)
    }
    val empty = Matchup(field = matchup.field)
    val clear = cleared?.let { MenuAct("Undo clear") { change(it) } }
        ?: MenuAct("Clear") {
            cleared = matchup
            onChange(empty)
        }.takeIf { matchup != empty }
    val acts = listOfNotNull(clear, MenuAct("Swap sides") { change(matchup.swapped()) })
    // The odds are for whole ships, and so would mislead.
    val damaged = remember(catalog, matchup) { catalog.hasDamage(matchup) }
    // With the sides they are of, since they stay in view while those of the next are worked out.
    val worked by produceState<Pair<Matchup, Odds?>?>(null, catalog, matchup, worker) {
        if (!damaged) value = matchup to withContext(worker) { matchup.odds(catalog) }
    }
    val manned = Side.entries.all { side -> matchup.party(side).counts.values.any { it > 0 } }
    val canFight = remember(catalog, matchup) { matchup.fight(catalog, seed = 0) != null }
    val others = battle != null && battle.now.matchup != matchup
    val back: (@Composable () -> Unit)? =
        battle?.let { { BattleRow(it, others, onBattle) } } ?: if (unreadable) ({ UnreadableRow() }) else null
    // A battle of these fleets that goes on has its own way to start over.
    val begin: (@Composable () -> Unit)? = if (live && canFight &&
        (battle == null || others || battle.now.step == null)
    ) {
        val kept = if (back != null) {
            Kept.Here
        } else if (elsewhere) {
            Kept.Elsewhere
        } else {
            Kept.None
        }
        ({ FightRow(kept, onFight) })
    } else {
        null
    }
    val said: (@Composable () -> Unit)? = note?.takeIf { canFight || back != null }?.let { { Quiet(it) } }
    val again: (@Composable () -> Unit)? = lastBattle?.takeIf { live && !unreadable }?.let {
        // Under two other rows it is one line, to keep the card low.
        { LastBattleRow(it, short = back != null && begin != null, onBringBack) }
    }
    val shown = worked?.takeIf { manned && !damaged }
    // Only where there are odds, those of the ground: then "Fight it out" is missed.
    val grounded = matchup.field == Battlefield.Ground && shown?.first?.field == Battlefield.Ground &&
        shown.second != null
    val ground: (@Composable () -> Unit)? = if (grounded) {
        { Quiet("Only a space battle can be fought out here.") }
    } else {
        null
    }
    val ways = listOfNotNull(back, begin, again, ground, said)
    val result = @Composable {
        Result(
            shown?.second,
            shown?.first?.rounds,
            damaged && manned,
            working = manned && !damaged && worked?.first != matchup,
            ways.takeIf {
                it.isNotEmpty()
            }?.let { rows -> { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { rows.forEach { it() } } } },
        )
    }
    if (onBack == null) {
        ActsInBar(acts)
        Sides(catalog, matchup, result, change, game)
    } else {
        Window {
            Column(Modifier.safeDrawingPadding()) {
                TopBar("Combat odds", onBack, actions = acts)
                Sides(catalog, matchup, result, change, game)
            }
        }
    }
}

@Composable
private fun Quiet(line: String) =
    Text(line, color = MaterialTheme.colorScheme.dim, style = MaterialTheme.typography.bodySmall)

/** The screen under its bar. */
@Composable
private fun Sides(
    catalog: Catalog,
    matchup: Matchup,
    result: @Composable () -> Unit,
    onChange: (Matchup) -> Unit,
    game: GameState?,
) {
    if (LocalExpanded.current) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = sideMargin()),
            Arrangement.spacedBy(sideMargin()),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                Field(matchup, onChange)
                Scrolling {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Side.entries.forEach {
                            SideSection(catalog, matchup, it, onChange, game, Modifier.weight(1f))
                        }
                    }
                    Fleets(catalog, matchup, onChange)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                Box(Modifier.widthIn(max = PaneWidth)) { result() }
                Scrolling {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Side.entries.forEach {
                            SideOptions(catalog, matchup, it, onChange, Modifier.weight(1f))
                        }
                    }
                    Beforehand(catalog, matchup, onChange)
                    Rounds(matchup, onChange)
                    NotCounted(catalog, matchup)
                }
            }
        }
    } else if (LocalLow.current && LocalRail.current) {
        // A phone on its side: the fleets have the whole height, and the result stands beside them.
        Row(Modifier.fillMaxSize().padding(horizontal = sideMargin()), Arrangement.spacedBy(sideMargin())) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Scrolling(top = 0.dp) {
                    Field(matchup, onChange)
                    Entries(catalog, matchup, onChange, game)
                }
            }
            // With large text or several ways it can be higher than the window.
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { result() }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = sideMargin()), Arrangement.spacedBy(8.dp)) {
            Field(matchup, onChange)
            result()
            Scrolling { Entries(catalog, matchup, onChange, game) }
        }
    }
}

/** All that is entered, where it stands in one column. */
@Composable
private fun Entries(catalog: Catalog, matchup: Matchup, onChange: (Matchup) -> Unit, game: GameState?) {
    Side.entries.forEach { SideSection(catalog, matchup, it, onChange, game) }
    Fleets(catalog, matchup, onChange)
    Side.entries.forEach { SideOptions(catalog, matchup, it, onChange) }
    Beforehand(catalog, matchup, onChange)
    Rounds(matchup, onChange)
    NotCounted(catalog, matchup)
}

/** Where the fight is. */
@Composable
private fun Field(matchup: Matchup, onChange: (Matchup) -> Unit) = Box(Modifier.grouped()) {
    Segments(Battlefield.entries, matchup.field, { it.label }, { onChange(matchup.copy(field = it)) })
}

@Composable
private fun Scrolling(top: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.widthIn(max = PaneWidth).padding(top = top, bottom = 16.dp), Arrangement.spacedBy(24.dp)) {
            content()
        }
    }
}
