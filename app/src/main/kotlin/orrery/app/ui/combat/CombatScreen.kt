package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import orrery.catalog.Catalog
import orrery.combat.Matchup
import orrery.combat.Odds
import orrery.combat.Side
import orrery.game.log.GameState

/** One calculation at a time. One that is overtaken before it starts never runs. */
private val oneAtATime = Dispatchers.Default.limitedParallelism(1)

private val ExpandedWidth = 840.dp

/**
 * The odds stay in view; the fleets and what modifies them scroll. Without [onBack] the shell leads away.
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
    val odds by produceState<Odds?>(null, catalog, matchup) {
        value = withContext(oneAtATime) { matchup.odds(catalog) }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            if (maxWidth >= ExpandedWidth) {
                Row(Modifier.padding(32.dp), Arrangement.spacedBy(32.dp)) {
                    Scrolling(Modifier.weight(1f).fillMaxHeight()) {
                        Header(matchup, targets = 64.dp, onChange, onBack)
                        Fleets(catalog, matchup, targets = 64.dp, onChange)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(16.dp)) {
                        Result(odds, matchup.rounds)
                        Scrolling {
                            Rounds(matchup, targets = 64.dp, onChange)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Side.entries.forEach {
                                    SideOptions(
                                        catalog,
                                        matchup,
                                        it,
                                        targets = 64.dp,
                                        onChange,
                                        Modifier.weight(1f),
                                        game,
                                    )
                                }
                            }
                            NotCounted(catalog, matchup)
                        }
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Header(matchup, targets = 48.dp, onChange, onBack)
                    Result(odds, matchup.rounds)
                    Scrolling {
                        Fleets(catalog, matchup, targets = 48.dp, onChange)
                        Rounds(matchup, targets = 48.dp, onChange)
                        Side.entries.forEach {
                            SideOptions(catalog, matchup, it, targets = 48.dp, onChange, game = game)
                        }
                        NotCounted(catalog, matchup)
                    }
                }
            }
        }
    }
}

@Composable
private fun Scrolling(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) { content() }
}
