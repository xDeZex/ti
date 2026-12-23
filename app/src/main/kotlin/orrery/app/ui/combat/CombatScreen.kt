package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.Segments
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.catalog.Catalog
import orrery.combat.Battlefield
import orrery.combat.Matchup
import orrery.combat.Odds
import orrery.combat.Side
import orrery.game.log.GameState

/** One calculation at a time. One that is overtaken before it starts never runs. */
private val oneAtATime = Dispatchers.Default.limitedParallelism(1)

/** R18 of docs/UX.md: a wider column parts a label from its control. */
private val PaneWidth = 640.dp

/**
 * The odds stay in view; the sides, their units and what modifies them scroll. Outside a game [onBack] leads away
 * from a bar of its own. In a game the frame has that bar, so the acts stand beside the battlefield.
 * With a [game], a side can be given to one of its seats.
 */
@Composable
fun CombatScreen(
    catalog: Catalog,
    matchup: Matchup,
    onChange: (Matchup) -> Unit,
    onBack: (() -> Unit)? = null,
    game: GameState? = null,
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
    val odds by produceState<Odds?>(null, catalog, matchup) {
        value = withContext(oneAtATime) { matchup.odds(catalog) }
    }
    if (onBack == null) {
        Fight(catalog, matchup, odds, change, game, acts)
    } else {
        Window {
            Column(Modifier.safeDrawingPadding()) {
                TopBar("Combat odds", onBack, actions = acts)
                Fight(catalog, matchup, odds, change, game, emptyList())
            }
        }
    }
}

/** The screen under its bar. [acts] are those that no bar holds. */
@Composable
private fun Fight(
    catalog: Catalog,
    matchup: Matchup,
    odds: Odds?,
    onChange: (Matchup) -> Unit,
    game: GameState?,
    acts: List<MenuAct>,
) {
    if (LocalExpanded.current) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = sideMargin()),
            Arrangement.spacedBy(sideMargin()),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                Controls(matchup, onChange, acts)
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
                Box(Modifier.widthIn(max = PaneWidth)) { Result(odds, matchup.rounds) }
                Scrolling {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Side.entries.forEach {
                            SideOptions(catalog, matchup, it, onChange, Modifier.weight(1f))
                        }
                    }
                    Rounds(matchup, onChange)
                    NotCounted(catalog, matchup)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = sideMargin()), Arrangement.spacedBy(8.dp)) {
            Controls(matchup, onChange, acts)
            Result(odds, matchup.rounds)
            Scrolling {
                Side.entries.forEach { SideSection(catalog, matchup, it, onChange, game) }
                Fleets(catalog, matchup, onChange)
                Side.entries.forEach { SideOptions(catalog, matchup, it, onChange) }
                Rounds(matchup, onChange)
                NotCounted(catalog, matchup)
            }
        }
    }
}

/** Where the fight is, and the acts on the whole screen: with their words where there is room, else in a menu. */
@Composable
private fun Controls(matchup: Matchup, onChange: (Matchup) -> Unit, acts: List<MenuAct>) {
    Row(Modifier.fillMaxWidth().grouped(), verticalAlignment = Alignment.CenterVertically) {
        Segments(Battlefield.entries, matchup.field, { it.label }, { onChange(matchup.copy(field = it)) })
        Spacer(Modifier.weight(1f))
        if (LocalExpanded.current) {
            acts.forEach { TextAction(it.text, it.run) }
        } else if (acts.isNotEmpty()) {
            RowMenu("combat", acts)
        }
    }
}

@Composable
private fun Scrolling(content: @Composable () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.widthIn(max = PaneWidth).padding(bottom = 16.dp), Arrangement.spacedBy(24.dp)) { content() }
    }
}
