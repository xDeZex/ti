package orrery.app.ui.score

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.IconAction
import orrery.app.ui.design.Key
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.RowMenu
import orrery.app.ui.design.ScrollingPane
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.Section
import orrery.app.ui.design.Stepper
import orrery.app.ui.design.grouped
import orrery.app.ui.design.touchTarget
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.VpSourceEntry
import orrery.catalog.VpValue
import orrery.game.Seat
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.score.Grant
import orrery.game.score.VpSource
import orrery.game.score.addPoints
import orrery.game.score.addableSources
import orrery.game.score.adjustPoints
import orrery.game.score.isMovable
import orrery.game.score.ledger
import orrery.game.score.losePoint
import orrery.game.score.ownSecrets
import orrery.game.score.points
import orrery.game.score.secretCount
import orrery.game.score.setSecretCount
import orrery.game.score.sourceName
import orrery.game.score.transferPoint
import orrery.game.setup.isEliminated
import orrery.game.setup.seatsPlaying

/** Above the cap on purpose: going past it is advice, not a wall. */
private const val MOST_SECRETS = 9

/** The ledger as a screen of its own; whose it is stays in sight above it. */
@Composable
internal fun LedgerPane(state: GameState, seat: Seat, onAct: (Command) -> Unit, onClose: () -> Unit) =
    ScrollingPane(top = { Head(state, seat, onClose) }) { Ledger(state, seat, onAct, onClose) }

@Composable
private fun Head(state: GameState, seat: Seat, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth().grouped().padding(start = 4.dp, end = 16.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val type = MaterialTheme.typography
    IconAction(OrreryIcons.Back, "Back", onClose)
    SeatGlyph(seat.color, Modifier.size(28.dp))
    Column(Modifier.weight(1f)) {
        Text(seat.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = type.headlineSmall)
        if (state.isEliminated(seat.id)) Text("Eliminated", style = type.bodyMedium)
    }
    val points = state.points(seat.id)
    Text(if (points == 1) "1 point" else "$points points", style = type.headlineSmall)
}

/** Where one seat's points came from, its secrets, and the other ways to a point; [onClose] is for back. */
@Composable
internal fun Ledger(state: GameState, seat: Seat, onAct: (Command) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val grants = state.ledger(seat.id)
    Section("Points from") {
        if (grants.isEmpty()) Padded { Text("No points yet", style = MaterialTheme.typography.bodyMedium) }
        grants.forEach { GrantRow(state, it, onAct) }
    }
    if (state.isEliminated(seat.id)) return
    Secrets(state, seat, onAct)
    // The ways to a point only act, and the total stands above.
    if (LocalReadOnly.current) return
    Section("Add points") {
        state.addableSources().forEach { AddableSource(it, state.sumFrom(it, seat), seat, onAct) }
    }
    ByHand(seat, state.points(seat.id), state.setup.ruleset.config.vpTarget, onAct)
}

@Composable
private fun GrantRow(state: GameState, grant: Grant, onAct: (Command) -> Unit) {
    val source = state.sourceName(grant.source)
    val lose = MenuAct(lossText(grant.points)) { onAct { losePoint(grant.id) } }
    val others = if (state.isMovable(grant)) state.seatsPlaying().filter { it.id != grant.seat } else emptyList()
    val moves = others.map { other ->
        MenuAct("Move to ${other.name}", seat = other) { onAct { transferPoint(grant.id, other.id) } }
    }
    ListRow(
        source,
        onClick = null,
        support = "Round ${grant.round}",
        trailing = {
            Worth(grant.points)
            RowMenu(source, listOf(lose) + moves)
        },
    )
}

@Composable
private fun Worth(points: Int) = Text(signed(points), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Secrets(state: GameState, seat: Seat, onAct: (Command) -> Unit) {
    var choosing by rememberSaveable(seat.id.index) { mutableStateOf(false) }
    Section("Secrets") {
        Stepper(
            "Held or scored",
            state.secretCount(seat.id),
            unlessReadOnly { count: Int -> onAct { setSecretCount(seat.id, count) } },
            state.ownSecrets(seat.id).size..MOST_SECRETS,
        )
        if (!LocalReadOnly.current) ListRow("Score a secret", { choosing = true }, trailing = { Chevron() })
    }
    if (choosing) SecretSheet(state, seat, onAct) { choosing = false }
}

/** A source worth a set number is one tap; one that depends on the game is given or taken one point at a time. */
@Composable
private fun AddableSource(source: VpSourceEntry, sum: Int, seat: Seat, onAct: (Command) -> Unit) {
    when (val vp = source.vp) {
        is VpValue.Fixed -> ListRow(
            source.name,
            { onAct { addPoints(seat.id, source.id) } },
            Modifier.semantics { contentDescription = "${source.name} ${signed(vp.points)}" },
            trailing = { Worth(vp.points) },
        )

        is VpValue.Varies -> Stepper(
            source.name,
            sum,
            { onAct { addPoints(seat.id, source.id, it - sum) } },
            -MOST_FROM_ONE..MOST_FROM_ONE,
        )
    }
}

/** Beyond what one source brings in any game. */
private const val MOST_FROM_ONE = 14

/** What [seat] has from a source whose value depends on the game. */
private fun GameState.sumFrom(source: VpSourceEntry, seat: Seat): Int =
    ledger(seat.id).filter { it.source == VpSource.Named(source.id) }.sumOf { it.points }

/** The way out when no source fits: the total moves, and the ledger says that it was by hand. */
@Composable
private fun ByHand(seat: Seat, points: Int, most: Int, onAct: (Command) -> Unit) = Section("Adjust by hand") {
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        val key = Modifier.size(touchTarget())
        Column(Modifier.weight(1f)) {
            Text("Total", style = type.titleMedium)
            Text("Points without a source", style = type.bodyMedium)
        }
        Key("−", { onAct { adjustPoints(seat.id, -1) } }, key, points > 0, "${seat.name} minus 1")
        Text(
            "$points",
            Modifier.widthIn(min = touchTarget()).semantics { contentDescription = "${seat.name} has $points" },
            textAlign = TextAlign.Center,
            style = type.headlineSmall,
        )
        Key("+", { onAct { adjustPoints(seat.id, 1) } }, key, points < most, "${seat.name} plus 1")
    }
}

/** What taking a ledger line away does to the seat's score. */
private fun lossText(points: Int) = when {
    points < 0 -> "Remove penalty"
    points == 0 -> "Take back"
    points == 1 -> "Lose point"
    else -> "Lose $points points"
}

private fun signed(points: Int) = when {
    points < 0 -> "−${-points}"
    points == 0 -> "0"
    else -> "+$points"
}
