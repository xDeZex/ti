package orrery.app.ui.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.grouped
import orrery.game.clock.resumeClock
import orrery.game.log.Command

/** Nobody can miss that the clocks stand still. */
@Composable
internal fun PausedView(forBattle: Boolean, onAct: (Command) -> Unit) = Column(
    Modifier.fillMaxSize().grouped().padding(16.dp),
    Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    val type = MaterialTheme.typography
    Text(
        "Paused",
        // The button first: in a low window the word would take all the height.
        Modifier.weight(1f, fill = false).fillMaxWidth(),
        autoSize = TextAutoSize.StepBased(72.sp, 220.sp),
        maxLines = 1,
        style = type.displayLarge.copy(lineHeight = 1.em, textAlign = TextAlign.Center),
    )
    if (forBattle) Text("Battle pause", style = type.headlineMedium)
    PrimaryButton(
        "Resume",
        { onAct { resumeClock() } },
        Modifier.fillMaxWidth(0.6f).height(96.dp),
        style = type.headlineMedium,
    )
}
