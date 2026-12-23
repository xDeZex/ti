package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * A count changed one at a time, within [range]: a row of its own in a [Section], bare elsewhere. Without an [onChange]
 * it is the count alone.
 */
@Composable
fun Stepper(
    label: String,
    value: Int,
    onChange: ((Int) -> Unit)?,
    range: IntRange,
    modifier: Modifier = Modifier,
    name: String = label,
) {
    val target = touchTarget()
    val inSection = LocalGroup.current != null
    val room = if (inSection) Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp) else Modifier
    Row(modifier.then(room), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (onChange != null) {
            Key("−", { onChange(value - 1) }, Modifier.size(target), value > range.first, "$name minus 1")
        }
        Text(
            "$value",
            Modifier.widthIn(min = target),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineSmall,
        )
        if (onChange != null) {
            Key("+", { onChange(value + 1) }, Modifier.size(target), value < range.last, "$name plus 1")
        }
    }
}
