package orrery.app.ui.design

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** The field and the first few matches below it; a phone's keyboard leaves more than this. */
private val InSight = 360.dp

/** A field whose matches stand below it: while it is typed in, they are scrolled into sight along with it. */
@Composable
fun SearchField(label: String, query: String, onQuery: (String) -> Unit) {
    val sight = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    LaunchedEffect(focused, query, keyboard) {
        if (!focused) return@LaunchedEffect
        withFrameNanos {} // The keyboard's new height and the new matches are laid out by then.
        sight.bringIntoView(Rect(Offset.Zero, Size(1f, with(density) { InSight.toPx() })))
        sight.bringIntoView() // Where there is less room, the field itself comes first.
    }
    OutlinedTextField(
        query,
        onQuery,
        Modifier
            .fillMaxWidth()
            .heightIn(min = touchTarget())
            .bringIntoViewRequester(sight)
            .onFocusChanged { focused = it.isFocused },
        label = { Text(label) },
        singleLine = true,
    )
}
