package orrery.app.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import orrery.app.ui.design.MoreBelow
import orrery.app.ui.design.NumberPad
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SecondaryButton
import orrery.app.ui.design.grouped
import orrery.app.ui.design.line
import orrery.app.ui.design.sideMargin
import orrery.app.ui.design.touchTarget
import orrery.game.GameId
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.agenda.Choice
import orrery.game.agenda.OpenAgenda
import orrery.game.agenda.Vote
import orrery.game.agenda.factionVotes
import orrery.game.agenda.onTable
import orrery.game.agenda.oneVoteEach
import orrery.game.agenda.votesFromPlanets
import orrery.game.log.GameState

/**
 * What the game says of a vote at present, which can change while it is made up: what the voter has [fromPlanets],
 * where that number comes from, and the seats that are [eliminated].
 */
internal data class BallotFacts(val fromPlanets: Int?, val basis: String?, val eliminated: Set<SeatId>)

/**
 * A vote as it is made up. One opened again starts from what was [cast]; a new one, or an abstention, from what the
 * voter has from planets, for as long as nothing is typed.
 */
@Stable
internal class BallotDraft(cast: Vote?, private val facts: State<BallotFacts>) {
    private var chosen by mutableStateOf(cast?.choice)

    /** A player who has been eliminated since can no longer be elected. */
    var choice: Choice?
        get() = chosen?.takeUnless { it is Choice.Player && it.seat in facts.value.eliminated }
        set(value) {
            chosen = value
        }
    private var typed by mutableStateOf(cast?.votes?.takeIf { it > 0 })
    val votes: Int get() = typed ?: facts.value.fromPlanets ?: 0

    /** Where the number from the planets comes from. */
    val basis: String? get() = facts.value.basis

    /** What it still needs before it can be cast. */
    val awaited: String?
        get() = when {
            choice == null -> "Choose an outcome"
            votes == 0 -> "Enter the votes"
            else -> null
        }

    /** [padded] is what the number pad makes of [votes]. */
    fun type(padded: Int) {
        typed = if (typed == null) typedOver(votes, padded) else padded
    }

    companion object {
        /** What was made up for another [vote] is not brought back. */
        fun saver(vote: String, cast: Vote?, facts: State<BallotFacts>) = listSaver<BallotDraft, String?>(
            save = { listOf(vote, Json.encodeToString(it.chosen), it.typed?.toString()) },
            restore = { (of, choice, typed) ->
                if (of != vote) return@listSaver null
                BallotDraft(cast, facts).also {
                    it.chosen = choice?.let { text -> Json.decodeFromString<Choice?>(text) }
                    it.typed = typed?.toInt()
                }
            },
        )
    }
}

/**
 * The vote half entered in one game, held above its screens: the ballots of Now and of table view are one, and it
 * outlasts a look at Home. There is one at a time: the ballot of another vote takes its place.
 */
@Stable
class HalfVote private constructor(private var left: Any?) {
    private var held: Pair<BallotDraft, Saver<BallotDraft, Any>>? = null

    /** What is held, if it is of the vote that [saver] is for. */
    internal fun take(saver: Saver<BallotDraft, Any>, new: () -> BallotDraft): BallotDraft {
        val draft = saved()?.let(saver::restore) ?: new()
        held = draft to saver
        return draft
    }

    internal fun forget() {
        left = null
        held = null
    }

    private fun saved(): Any? {
        val (draft, saver) = held ?: return left
        return with(saver) { SaverScope { true }.save(draft) }
    }

    companion object {
        /** As any saved state is brought back whatever its inputs were, it says of which [game] it is. */
        private fun saver(game: String) = listSaver<HalfVote, Any>(
            save = { half -> half.saved()?.let { listOf(game, it) }.orEmpty() },
            restore = { (of, vote) -> if (of == game) HalfVote(vote) else null },
        )

        /** That of [game]; another one starts without any. */
        @Composable
        fun remember(game: GameId?): HalfVote {
            val name = game?.value.orEmpty()
            return rememberSaveable(name, saver = saver(name)) { HalfVote(null) }
        }
    }
}

/** Null where nobody holds one, and the ballot keeps its own. */
val LocalHalfVote = compositionLocalOf<HalfVote?> { null }

/**
 * Starts over with each voter, after each vote and after an undo that changes the vote, and is still there after a
 * look at a tool and after planets are exhausted or readied. It is the one in [half], where that is given.
 */
@Composable
internal fun rememberBallotDraft(
    state: GameState,
    open: OpenAgenda,
    voter: SeatId,
    cast: Vote?,
    half: HalfVote? = null,
): BallotDraft {
    val fromPlanets = state.votesFromPlanets(voter)
    val basis = if (state.oneVoteEach()) {
        "One vote each under Representative Government"
    } else {
        fromPlanets?.let { basisOf(it, state.factionVotes(voter)) }
    }
    val facts = rememberUpdatedState(BallotFacts(fromPlanets, basis, state.setup.eliminated))
    // Under one vote each a typed number would mean something else, so that law starts the draft over.
    val vote = listOf(state.onTable(), open, voter, cast, state.oneVoteEach()).toString()
    val saver = BallotDraft.saver(vote, cast, facts)
    val new = { BallotDraft(cast, facts) }
    if (half != null) return remember(half, vote) { half.take(saver, new) }
    return rememberSaveable(vote, saver = saver, init = new)
}

private fun basisOf(votes: Int, added: Int) = if (added == 0 || votes == 0) {
    "From tracked planets: $votes"
} else {
    "From tracked planets: ${votes - added}, and $added for Zeal"
}

/** The number pad as high as the pane and its dock, on the dock's ground, its number small for all keys to be whole. */
@Composable
internal fun LowPad(draft: BallotDraft, showsValue: Boolean) = Column(
    Modifier
        .fillMaxHeight()
        .grouped()
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp),
    Arrangement.Center,
) {
    SmallNumber { NumberPad(draft.votes, draft::type, showsValue = showsValue) }
}

/** The number as low as a heading. */
@Composable
internal fun SmallNumber(content: @Composable () -> Unit) {
    val type = MaterialTheme.typography
    MaterialTheme(typography = type.copy(displayMedium = type.headlineMedium), content = content)
}

/** Whether a [LowPad] in [height] has room for the number above its four rows of keys. */
@Composable
internal fun numberFits(height: Dp): Boolean {
    val number = MaterialTheme.typography.headlineMedium.line()
    // The keys and the gaps between all five.
    return height >= number + touchTarget() * 4 + 32.dp
}

/**
 * The number pad on the right; on the left, as high as the pad, [content], what is awaited and the [acts]. Content that
 * [informs] stands on the screen's background, which the dock leaves open there.
 */
@Composable
internal fun BesidePad(
    draft: BallotDraft,
    acts: @Composable () -> Unit,
    informs: Boolean = false,
    content: @Composable () -> Unit,
) {
    val margin = sideMargin()
    val open = if (informs) MaterialTheme.colorScheme.background else Color.Transparent
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val scroll = rememberScrollState()
            // The space under the last of it is nothing to scroll to.
            val below = with(LocalDensity.current) { 8.dp.roundToPx() }
            // No height of its own, so that the pad beside it sets the row's.
            Column(
                Modifier
                    .weight(1f)
                    .height(0.dp)
                    .drawBehind {
                        // From the edge of the screen to halfway to the pad.
                        val left = margin.toPx()
                        drawRect(open, Offset(-left, 0f), Size(left + size.width + 8.dp.toPx(), size.height))
                    }
                    .verticalScroll(scroll)
                    .padding(vertical = if (informs) 8.dp else 0.dp),
                Arrangement.spacedBy(8.dp),
            ) { content() }
            MoreBelow { scroll.maxValue - scroll.value > below }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FromPlanets(draft)
                Awaited(draft)
                acts()
            }
        }
        NumberPad(draft.votes, draft::type)
    }
}

/** The number of votes, typed, under what the planets say. */
@Composable
internal fun Votes(draft: BallotDraft, modifier: Modifier) =
    Column(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        FromPlanets(draft)
        NumberPad(draft.votes, draft::type)
    }

@Composable
internal fun FromPlanets(draft: BallotDraft) {
    draft.basis?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun Awaited(draft: BallotDraft, modifier: Modifier = Modifier) {
    draft.awaited?.let { Text(it, modifier, style = MaterialTheme.typography.bodyMedium) }
}

/** Brass, unless it is the vote of [other], who does not play on this device. */
@Composable
internal fun Cast(draft: BallotDraft, other: Seat? = null, onCast: (Choice, Int) -> Unit) {
    val choice = draft.choice
    val votes = draft.votes
    val cast = { if (choice != null) onCast(choice, votes) }
    val ready = draft.awaited == null
    if (other == null) {
        PrimaryButton("Cast", cast, Modifier.fillMaxWidth(), enabled = ready)
    } else {
        SecondaryButton("Cast ${other.name}'s vote", cast, Modifier.fillMaxWidth(), enabled = ready)
    }
}

/**
 * [padded] is what the number pad makes of [filledIn], a number nobody typed. A digit starts a new number instead of
 * being added to it; Delete and Clear do as they say.
 */
private fun typedOver(filledIn: Int, padded: Int) = if (filledIn > 0 && padded / 10 == filledIn) padded % 10 else padded
