package orrery.app.ui.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import orrery.app.SessionState
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.TextAction
import orrery.app.ui.design.grouped
import orrery.app.ui.design.sideMargin
import orrery.game.Seat
import orrery.game.log.GameSummary
import orrery.game.log.PointsFrom
import orrery.game.log.gameSummary
import orrery.game.score.Standing
import orrery.game.score.standings
import orrery.game.setup.seat

/** On what is shared, so that a test can read it from the top. */
internal const val SUMMARY = "summary"

/**
 * The game in numbers: the winner, standings, points by round and by source, and where the time went. It fills the
 * height it gets and scrolls in it, above a bar with the act that shares it. [onShare] gets a picture of everything
 * above that bar, also of what is scrolled out of sight.
 */
@Composable
fun SummarySection(session: SessionState, onShare: (Bitmap) -> Unit, modifier: Modifier = Modifier) {
    val summary = remember(session.log) { gameSummary(session.catalog, session.log) }
    // The winner first, then by points.
    val standings = session.game.standings().sortedByDescending { it.seat.id == session.game.score.winner }
    val picture = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = sideMargin(), vertical = 8.dp),
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .testTag(SUMMARY)
                    .drawWithContent {
                        picture.record { this@drawWithContent.drawContent() }
                        drawLayer(picture)
                    }
                    // Inside what is recorded, or the picture would have no ground.
                    .background(MaterialTheme.colorScheme.background)
                    .padding(8.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                Headline(session)
                Standings(standings)
                Title("Points by round")
                RoundChart(summary.rounds, standings.map { it.seat }, session.ruleset.config.vpTarget)
                Title("Points by source")
                Sources(session, standings, summary)
                Title("Time")
                Times(standings.map { it.seat }, summary)
            }
        }
        // The frame's top bar takes no act from a screen, so the share stands in a bar of its own.
        Row(
            Modifier.padding(horizontal = sideMargin()).widthIn(max = 640.dp).fillMaxWidth().grouped(),
            Arrangement.End,
        ) {
            TextAction(
                "Share as image",
                { scope.launch { onShare(picture.toImageBitmap().asAndroidBitmap()) } },
                icon = OrreryIcons.Share,
            )
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Headline(session: SessionState) {
    val style = MaterialTheme.typography.headlineLarge
    val winner = session.game.score.winner?.let(session.game::seat)
    if (winner == null) {
        Text("Round ${session.game.round.number}, still playing", style = style)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        SeatGlyph(winner.color, Modifier.size(28.dp))
        Text("${winner.name} wins", style = style)
    }
}

@Composable
private fun Standings(standings: List<Standing>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        standings.forEachIndexed { index, standing ->
            SeatLine(standing.seat, "${standing.points} VP", "${index + 1}. ${standing.seat.name} ${standing.points}")
        }
    }
}

/** A seat's glyph and name with [value] at the end; read out as [description]. */
@Composable
internal fun SeatLine(seat: Seat, value: String, description: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        SeatGlyph(seat.color, Modifier.size(20.dp))
        Text(seat.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sources(session: SessionState, standings: List<Standing>, summary: GameSummary) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        standings.forEach { (seat, points) ->
            Column(Modifier.width(260.dp), Arrangement.spacedBy(4.dp)) {
                SeatLine(seat, "$points", "${seat.name}: $points points")
                val rows = summary.sources[seat.id].orEmpty()
                if (rows.isEmpty()) Text("No points", style = MaterialTheme.typography.bodyLarge)
                rows.forEach { row ->
                    val label = session.label(row.from, row.points)
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                            contentDescription = "${seat.name}: $label ${row.points}"
                        },
                        Arrangement.spacedBy(8.dp),
                    ) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text("${row.points}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

private fun SessionState.label(from: PointsFrom, points: Int): String = when (from) {
    PointsFrom.PublicObjectives -> "Public objectives"
    PointsFrom.SecretObjectives -> "Secret objectives"
    PointsFrom.Custodians -> "Custodians"
    PointsFrom.Imperial -> "Imperial"
    is PointsFrom.Named -> ruleset.vpSource(from.id)?.name ?: from.id.value
    PointsFrom.ByHand -> "By hand"
    PointsFrom.Limit -> if (points < 0) "Over the target" else "Below zero"
}
