package orrery.app.ui.galaxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Padded
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.SeatRow
import orrery.app.ui.design.SeatState
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.Section
import orrery.app.ui.design.Segments
import orrery.app.ui.design.StageHead
import orrery.app.ui.design.TwoPanes
import orrery.app.ui.design.grouped
import orrery.app.ui.design.rememberTick
import orrery.galaxy.Atlas
import orrery.galaxy.Draft
import orrery.galaxy.Faction
import orrery.galaxy.FactionPick
import orrery.galaxy.Hand
import orrery.galaxy.PLAYERS
import orrery.galaxy.Pick
import orrery.galaxy.PositionPick
import orrery.galaxy.SlicePick

/** The three things a player takes, one on each of their turns. */
private enum class Kind { Slice, Faction, Position }

private fun Hand.lacks(kind: Kind): Boolean = when (kind) {
    Kind.Slice -> slice == null
    Kind.Faction -> faction == null
    Kind.Position -> position == null
}

/** Whose turn it is and what is left to take. [onUndoNew] brings back the draft this one replaced, if it did. */
@Composable
internal fun DraftPicks(
    atlas: Atlas,
    draft: Draft,
    onPick: (Pick) -> Unit,
    onUndo: () -> Unit,
    onUndoNew: (() -> Unit)?,
    onChangeSetup: () -> Unit,
) {
    val turn = draft.turn ?: return
    val name = draft.settings.name(turn)
    val hand = draft.hand(turn)
    var chosen by rememberSaveable(draft.picks.size) { mutableStateOf<Kind?>(null) }
    val kind = chosen ?: Kind.entries.first(hand::lacks)
    val tick = rememberTick()
    val take = { pick: Pick ->
        tick()
        onPick(pick)
    }
    val lacking = Kind.entries.filter(hand::lacks).map { it.name.lowercase() }
    val open = listOfNotNull(
        lacking.dropLast(1).joinToString().ifEmpty { null },
        lacking.last(),
    ).joinToString(" or ")

    val low = LocalLow.current
    val head: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Turn(draft, turn)
            Segments(Kind.entries, kind, { it.name }, { chosen = it }, Modifier.fillMaxWidth().grouped())
        }
    }

    TwoPanes(side = { Players(draft, turn) }) {
        // Each pick has a list of its own, at its top and not where the player before left it.
        key(draft.picks.size) {
            ActionPane(
                dock = {
                    Acts(null) {
                        if (draft.picks.isEmpty() && onUndoNew != null) {
                            SecondaryButton("Undo new draft", onUndoNew)
                        } else {
                            val last = draft.lastPick()
                            val says = if (last == null) "Undo" else "Undo: $last"
                            SecondaryButton(says, onUndo, enabled = last != null)
                        }
                    }
                },
                hint = "$name picks: $open",
                head = if (low) null else head,
            ) { expanded ->
                // A low window has no height to keep it in sight and still show what there is to take.
                if (low) head()
                when (kind) {
                    Kind.Slice -> SliceChoices(atlas, draft, take)
                    Kind.Faction -> FactionChoices(draft, take)
                    Kind.Position -> PositionChoices(draft, take)
                }
                if (!expanded) Players(draft, turn)
                Section(null) { ListRow("Change setup", onChangeSetup, trailing = { Chevron() }) }
            }
        }
    }
}

@Composable
private fun Turn(draft: Draft, turn: Int) {
    // Whose turn it is depends only on how many picks are made, so any pick stands for the next one.
    val next = draft.copy(picks = draft.picks + PositionPick(1)).turn?.takeIf { it != turn }
    val seat = draft.settings.seat(turn)
    StageHead(
        seat.copy(name = "${seat.name} picks"),
        support = "Pick ${draft.picks.size + 1} of ${PLAYERS * 3} · round ${draft.round} of 3",
        next = next?.let { "Next: ${draft.settings.name(it)}" },
    )
}

@Composable
private fun SliceChoices(atlas: Atlas, draft: Draft, onPick: (Pick) -> Unit) = Section("Slices") {
    // To compare them, as many as can be must be in sight: a wide row holds several tiles on a line.
    val apart = if (LocalExpanded.current) " · " else "\n"
    draft.slices.forEachIndexed { index, slice ->
        Choice(draft, SlicePick(index), "Slice ${index + 1}", onPick, slice.sums(), "\n${slice.contents(atlas, apart)}")
    }
}

/** One row for a faction; for one that borrows and is still free, one for each home it may choose. */
@Composable
private fun FactionChoices(draft: Draft, onPick: (Pick) -> Unit) = Section("Factions") {
    draft.pool.forEach { faction ->
        val lenders = draft.lendersOf(faction)
        if (lenders.isEmpty() || draft.takenBy(FactionPick(faction.id)) != null) {
            Choice(draft, FactionPick(faction.id), draft.nameWithHome(faction), onPick)
        } else {
            lenders.forEach {
                Choice(draft, FactionPick(faction.id, it.id), "${faction.name}, home of ${it.name}", onPick)
            }
        }
    }
}

@Composable
private fun PositionChoices(draft: Draft, onPick: (Pick) -> Unit) = Section("Table position") {
    (1..PLAYERS).forEach { position ->
        Choice(
            draft,
            PositionPick(position),
            if (position ==
                1
            ) {
                "Position 1 · Speaker"
            } else {
                "Position $position"
            },
            onPick,
        )
    }
}

/**
 * A row for [pick], which says who has it once it is gone. [summary] is what still reads then; [detail] is only
 * for choosing.
 */
@Composable
private fun Choice(
    draft: Draft,
    pick: Pick,
    title: String,
    onPick: (Pick) -> Unit,
    summary: String? = null,
    detail: String = "",
) {
    val taker = draft.takenBy(pick)?.let(draft.settings::seat)
    val support = if (taker == null) {
        summary?.let { it + detail }
    } else {
        listOfNotNull("Taken by ${taker.name}", summary).joinToString("\n")
    }
    ListRow(
        title,
        // What is taken is no choice any more: it only says who has it, and stays readable.
        if (taker == null) ({ onPick(pick) }) else null,
        // One thing to TalkBack also when it cannot be tapped.
        Modifier.testTag("pick").semantics(mergeDescendants = true) {},
        support = support,
        leading = taker?.let { { SeatGlyph(it.color) } },
        enabled = taker != null || draft.allows(pick),
    )
}

/** Who took what with the last pick, as Undo is to say it; null before the first. */
internal fun Draft.lastPick(): String? {
    val pick = picks.lastOrNull() ?: return null
    val name = settings.name(checkNotNull(takenBy(pick)))
    val what = when (pick) {
        is SlicePick -> "slice ${pick.index + 1}"
        is FactionPick -> pool.first { it.id == pick.id }.name
        is PositionPick -> "position ${pick.position}"
    }
    return "$name took $what"
}

/** The faction's name, with whose home it plays on if that is another's. */
internal fun Draft.nameWithHome(faction: Faction): String {
    val lender = homeOf(faction)?.takeIf { it != faction } ?: return faction.name
    return "${faction.name}, home of ${lender.name}"
}

/** What each player holds, in picking order. */
@Composable
private fun Players(draft: Draft, turn: Int) = Section("Players") {
    draft.order.forEach { player ->
        val hand = draft.hand(player)
        val held = listOfNotNull(
            hand.position?.let { "position $it" },
            hand.faction?.let(draft::nameWithHome),
            hand.slice?.let { "slice ${it + 1}" },
        )
        SeatRow(
            draft.settings.seat(player),
            if (player == turn) SeatState.Active else SeatState.Waiting,
            support = held.joinToString().ifEmpty { "nothing yet" },
        )
    }
    Padded { Text("Order: ${draft.order.joinToString { draft.settings.name(it) }}, then back and forth") }
}
