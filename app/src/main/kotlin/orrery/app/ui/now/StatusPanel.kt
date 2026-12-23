package orrery.app.ui.now

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.PinnedPane
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.QuietButton
import orrery.app.ui.design.touchTarget
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStatus
import orrery.game.round.finishStep
import orrery.game.round.initiativeOrder
import orrery.game.round.phaseAfterStatus
import orrery.game.round.stepsToDo
import orrery.game.setup.nameOf

/**
 * The status phase as a checklist, one tap per step, and the way out of it, done or not. [onScore] is null where the
 * score is on screen already.
 */
@Composable
internal fun StatusPanel(state: GameState, onAct: (Command) -> Unit, onScore: (() -> Unit)?) {
    val toDo = state.stepsToDo()
    PinnedPane(buttons = {
        if (onScore != null && toDo.any { it in ON_SCORE }) {
            QuietButton("Open score", onScore, Modifier.fillMaxWidth())
        }
        WaysOut(state, done = toDo.isEmpty(), onAct)
    }) {
        Text("Round ${state.round.number} · Status", style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusStep.entries.forEachIndexed { index, step ->
                StepRow(
                    number = index + 1,
                    step = step,
                    status = when (step) {
                        toDo.firstOrNull() -> StepStatus.Next
                        in toDo -> StepStatus.ToDo
                        else -> StepStatus.Done
                    },
                    detail = if (step == StatusStep.ScoreObjectives && step in toDo) {
                        state.initiativeOrder().joinToString(" · ") { state.nameOf(it) }
                    } else {
                        null
                    },
                    onDone = { onAct { finishStep(step) } },
                )
            }
        }
    }
}

/** The steps that are recorded on the score. */
private val ON_SCORE = setOf(StatusStep.ScoreObjectives, StatusStep.RevealObjective)

/** The next phase, and the other one for a table that sees it differently. */
@Composable
private fun WaysOut(state: GameState, done: Boolean, onAct: (Command) -> Unit) {
    val next = state.phaseAfterStatus()
    val other = if (next == Phase.Agenda) Phase.Strategy else Phase.Agenda
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietButton(state.destination(other), { onAct { finishStatus(other) } })
        PrimaryButton(
            (if (done) "" else "Finish all: ") + state.destination(next),
            { onAct { finishStatus() } },
            Modifier.weight(1f),
        )
    }
}

/** Where leaving for [phase] takes the table. */
private fun GameState.destination(phase: Phase): String =
    if (phase == Phase.Agenda) "Agenda phase" else "Round ${round.number + 1}"

private enum class StepStatus(val spoken: String) { Next("Next step"), ToDo("To do"), Done("Done") }

/** The whole row is the target. A done step carries a tick, so colour is not all that tells it apart. */
@Composable
private fun StepRow(number: Int, step: StatusStep, status: StepStatus, detail: String?, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val done = status == StepStatus.Done
    Surface(
        onDone,
        Modifier.fillMaxWidth().semantics { stateDescription = status.spoken },
        enabled = !done,
        shape = MaterialTheme.shapes.medium,
        color = when (status) {
            StepStatus.Next -> colors.surfaceContainerHighest
            StepStatus.ToDo -> colors.surfaceContainer
            StepStatus.Done -> colors.surface
        },
        contentColor = colors.onSurface.copy(alpha = if (done) 0.7f else 1f),
        border = if (status == StepStatus.Next) BorderStroke(2.dp, colors.onSurface) else null,
    ) {
        Row(
            Modifier.heightIn(min = touchTarget()).padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Text("$number", Modifier.width(20.dp), style = type.headlineSmall)
            Column(Modifier.weight(1f)) {
                Text(step.text, style = if (status == StepStatus.Next) type.titleMedium else type.bodyLarge)
                if (detail != null) Text(detail, style = type.bodyMedium)
            }
            if (done) Tick()
        }
    }
}

/** Drawn, so that it does not hang on a font having the character. */
@Composable
private fun Tick() {
    val tint = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val width = 3.dp.toPx()
        val low = Offset(size.width * 0.4f, size.height * 0.75f)
        drawLine(tint, Offset(size.width * 0.15f, size.height * 0.5f), low, width, StrokeCap.Round)
        drawLine(tint, low, Offset(size.width * 0.85f, size.height * 0.25f), width, StrokeCap.Round)
    }
}
