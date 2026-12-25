package orrery.app.ui.now

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Chevron
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.LocalReadOnly
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.SeatChips
import orrery.app.ui.design.Section
import orrery.app.ui.design.StageTitle
import orrery.app.ui.design.unlessReadOnly
import orrery.catalog.Objective
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStatus
import orrery.game.round.finishStep
import orrery.game.round.initiativeOrder
import orrery.game.round.phaseAfterStatus
import orrery.game.round.statusReminders
import orrery.game.round.stepsToDo
import orrery.game.round.takeCustodians
import orrery.game.round.turnUp
import orrery.game.score.custodiansTaken
import orrery.game.score.deckSpent
import orrery.game.score.endGame
import orrery.game.score.revealedObjectives
import orrery.game.score.winnerChoices
import orrery.game.setup.nameOf
import orrery.game.setup.seatsPlaying

/** The steps that need no record of their own: the table does them side by side. */
private val AT_THE_TABLE = StatusStep.entries - setOf(StatusStep.ScoreObjectives, StatusStep.RevealObjective)

/** What the scoring step asks for, short of the order the stage spells out. */
private val StatusStep.title get() = if (this == StatusStep.ScoreObjectives) "Score objectives" else text

private val StatusStep.number get() = ordinal + 1

/**
 * The status phase one step at a time: the stage is the first step still to do. [scoring] is what the first one needs,
 * [reveal] the search for the next card. With [beside] the steps to come stand in the side pane.
 */
@Composable
internal fun StatusPanel(
    state: GameState,
    onAct: (Command) -> Unit,
    scoring: @Composable () -> Unit,
    reveal: @Composable (onPick: (Objective) -> Unit, onClose: () -> Unit) -> Unit,
    beside: Boolean,
    busy: Boolean,
) = when (state.stepsToDo().firstOrNull()) {
    StatusStep.ScoreObjectives -> ScoringStep(state, onAct, scoring, beside, busy)
    StatusStep.RevealObjective -> RevealStep(state, onAct, reveal, beside, busy)
    else -> TableSteps(state, onAct, busy)
}

@Composable
private fun ScoringStep(
    state: GameState,
    onAct: (Command) -> Unit,
    scoring: @Composable () -> Unit,
    beside: Boolean,
    busy: Boolean,
) = ActionPane(
    dock = {
        Acts(null) {
            PrimaryButton(
                "Scoring done",
                { onAct { finishStep(StatusStep.ScoreObjectives) } },
                Modifier.fillMaxWidth(),
            )
        }
    },
    hint = state.hintAfter(StatusStep.ScoreObjectives),
    busy = busy,
) {
    val order = state.initiativeOrder().joinToString { state.nameOf(it) }
    val reminders = state.statusReminders(StatusStep.ScoreObjectives)
    StageTitle("1 · Score objectives", (listOf("In this order: $order") + reminders).joinToString("\n"))
    scoring()
    if (!beside) Then(state, StatusStep.ScoreObjectives)
    LeaveEarly(state, onAct)
}

@Composable
private fun RevealStep(
    state: GameState,
    onAct: (Command) -> Unit,
    reveal: @Composable (onPick: (Objective) -> Unit, onClose: () -> Unit) -> Unit,
    beside: Boolean,
    busy: Boolean,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val tick = { onAct { finishStep(StatusStep.RevealObjective) } }
    // An event may have every card lie open from the start; then no card is to come and none is missing.
    val allOpen = state.setup.ruleset.publicsOpenFromSetup
    val spent = state.deckSpent()
    // Whom Score offers too: one who got to the target first wins, though another leads on initiative.
    val choices = state.winnerChoices()
    val winner = choices.seats.firstOrNull()
    ActionPane(
        dock = {
            Acts(null) {
                val wide = Modifier.fillMaxWidth()
                when {
                    allOpen -> PrimaryButton("Nothing to reveal", tick, wide)

                    spent -> PrimaryButton(
                        "End the game",
                        { winner?.let { onAct { endGame(it, choices) } } },
                        wide,
                    )

                    else -> PrimaryButton("Reveal objective", { choosing = true }, wide)
                }
            }
        },
        hint = when {
            allOpen -> "Every objective is face up"
            spent -> "No objective is left to reveal" + winner?.let { ": ${state.nameOf(it)} wins" }.orEmpty()
            else -> state.hintAfter(StatusStep.RevealObjective)
        },
        busy = busy,
    ) {
        StageTitle("2 · Reveal an objective", "The speaker turns up the next card")
        val open = state.revealedObjectives()
        if (open.isNotEmpty()) {
            Section("Face up") {
                open.forEach { ListRow("${it.name} · ${it.vp} VP", onClick = null, support = it.condition) }
            }
        }
        if (!beside) Then(state, StatusStep.RevealObjective)
        LeaveEarly(state, onAct) {
            // A card turned up on Score is face up, but this step does not know it.
            if (!allOpen) {
                ListRow("Already revealed", tick, support = "Go on without another card", trailing = {
                    Chevron()
                })
            }
        }
    }
    if (choosing) {
        reveal(
            { card ->
                choosing = false
                val faceUp = state.score.revealed.size
                onAct { turnUp(card.id, faceUp) }
            },
            { choosing = false },
        )
    }
}

@Composable
private fun TableSteps(state: GameState, onAct: (Command) -> Unit, busy: Boolean) {
    val next = state.phaseAfterStatus()
    val other = state.otherWay()
    val toDo = state.stepsToDo()
    ActionPane(
        dock = {
            Acts(null) {
                PrimaryButton(
                    "All done: ${state.destination(next)}",
                    { onAct { finishStatus(next) } },
                    Modifier.fillMaxWidth(),
                )
            }
        },
        busy = busy,
    ) {
        val readOnly = LocalReadOnly.current
        StageTitle("At the table", "Tick off, or finish them together".takeUnless { readOnly })
        Section(null) {
            AT_THE_TABLE.forEach { step ->
                val done = step !in toDo
                StepRow(
                    step,
                    done,
                    if (done) "Done" else "To do",
                    unlessReadOnly { onAct { finishStep(step) } },
                    reminder = state.statusReminders(step).joinToString("\n").ifEmpty { null },
                )
            }
        }
        if (!readOnly) {
            Section("Or go on to") {
                CustodiansTaken(state, onAct)
                val without = if (other == Phase.Strategy) " without agendas" else ""
                ListRow(state.destination(other) + without, { onAct { finishStatus(other) } }, trailing = { Chevron() })
            }
        }
    }
}

/** The eight steps, for the side pane: where the table is, and what is done. */
@Composable
internal fun StatusSteps(state: GameState) {
    val toDo = state.stepsToDo()
    Section("Status phase") {
        StatusStep.entries.forEach { step ->
            val current = step == toDo.firstOrNull()
            val spoken = when {
                current -> "Next step"
                step in toDo -> "To do"
                else -> "Done"
            }
            StepRow(step, done = step !in toDo, spoken, onDone = null, current)
        }
    }
}

/** A done step carries a tick, so colour is not all that tells it apart. */
@Composable
private fun StepRow(
    step: StatusStep,
    done: Boolean,
    spoken: String,
    onDone: (() -> Unit)?,
    current: Boolean = false,
    reminder: String? = null,
) = ListRow(
    step.title,
    // Done, it only informs: still read by day, which a faded one is not.
    onDone.takeUnless { done },
    Modifier.semantics(mergeDescendants = true) {
        stateDescription = spoken
        if (done && onDone != null) disabled()
    },
    support = reminder,
    leading = { Number("${step.number}") },
    trailing = if (done) ({ Icon(OrreryIcons.Tick, contentDescription = null) }) else null,
    selected = current,
)

@Composable
private fun Number(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

/** What comes after [step], where no side pane shows it. */
@Composable
private fun Then(state: GameState, step: StatusStep) {
    val toCome = state.stepsToDo().filter { it > step }
    if (toCome.isEmpty()) return
    val table = toCome.count { it in AT_THE_TABLE }
    Section("Then") {
        if (StatusStep.RevealObjective in toCome) {
            ListRow(StatusStep.RevealObjective.title, onClick = null, leading = { Number("2") })
        }
        if (table > 0) {
            val steps = if (table == 1) "1 step" else "$table steps"
            ListRow("At the table: $steps", onClick = null, leading = { Number("3-8") })
        }
    }
}

/** Both ways on with steps still to do, the expected one first; [more] is what else goes past this step. */
@Composable
private fun LeaveEarly(state: GameState, onAct: (Command) -> Unit, more: @Composable () -> Unit = {}) {
    if (LocalReadOnly.current) return
    Section("Skip ahead") {
        more()
        val next = state.phaseAfterStatus()
        val other = state.otherWay()
        ListRow(state.destination(next), { onAct { finishStatus(next) } }, trailing = { Chevron() })
        ListRow(state.destination(other), { onAct { finishStatus(other) } }, trailing = { Chevron() })
    }
}

/**
 * While nobody has the custodians token: a row that asks in place who took it. The answer records the point and leads
 * on to the agenda phase. Only from the steps at the table on, since before them it would skip scoring or the reveal.
 */
@Composable
private fun CustodiansTaken(state: GameState, onAct: (Command) -> Unit) {
    if (state.custodiansTaken()) return
    var asking by rememberSaveable { mutableStateOf(false) }
    ListRow(
        "Custodians token taken",
        { asking = !asking },
        support = if (asking) "Who took it?" else "Its point, then the agenda phase",
        selected = asking,
    )
    if (asking) Padded { SeatChips(state.seatsPlaying(), { seat -> onAct { takeCustodians(seat.id) } }) }
}

/** For a table that sees it differently. */
private fun GameState.otherWay() = if (phaseAfterStatus() == Phase.Agenda) Phase.Strategy else Phase.Agenda

/** Where leaving for [phase] takes the table. */
private fun GameState.destination(phase: Phase): String =
    if (phase == Phase.Agenda) "Agenda phase" else "Round ${round.number + 1}"

private val COUNTS = listOf("one", "two", "three", "four", "five", "six")

/** What finishing [step] leads to. */
private fun GameState.hintAfter(step: StatusStep): String? {
    val toCome = stepsToDo().filter { it > step }
    return when {
        toCome.isEmpty() -> null
        toCome.first() == StatusStep.RevealObjective -> "Next: reveal an objective"
        toCome.size == 1 -> "Next: one step at the table"
        else -> "Next: ${COUNTS[toCome.size - 1]} steps at the table"
    }
}
