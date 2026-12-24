package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Nobody has this many of anything at the table. */
private const val LARGEST = 9999

/** The number of a [NumberPad], also where it stands apart from its keys. */
@Composable
fun EnteredNumber(value: Int, modifier: Modifier = Modifier) = Text(
    "$value",
    modifier.semantics { contentDescription = "Entered $value" },
    style = MaterialTheme.typography.displayMedium,
)

/** Types a whole number from 0 up; a digit that would pass 9999 is ignored. */
@Composable
fun NumberPad(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, showsValue: Boolean = true) {
    val target = touchTarget()
    val key = Modifier.size(target * 1.5f, target)
    val gap = Arrangement.spacedBy(8.dp)

    @Composable
    fun Digit(digit: Int) = Key("$digit", {
        val typed = value * 10 + digit
        if (typed <= LARGEST) onChange(typed)
    }, key)

    Column(modifier, gap, Alignment.CenterHorizontally) {
        if (showsValue) EnteredNumber(value)
        for (row in listOf(1..3, 4..6, 7..9)) {
            Row(horizontalArrangement = gap) { row.forEach { Digit(it) } }
        }
        Row(horizontalArrangement = gap) {
            Key("Clear", { onChange(0) }, key)
            Digit(0)
            Key("", { onChange(value / 10) }, key, description = "Delete", icon = OrreryIcons.Backspace)
        }
    }
}
