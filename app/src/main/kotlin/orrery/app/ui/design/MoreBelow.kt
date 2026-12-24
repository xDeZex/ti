package orrery.app.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Marks the cue that there is more to scroll to. */
internal const val MORE_BELOW = "more below"

/** The cue under what scrolls while there is more below: a line and a chevron. */
@Composable
fun MoreBelow(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().testTag(MORE_BELOW), contentAlignment = Alignment.TopCenter) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Icon(OrreryIcons.ChevronDown, null, Modifier.size(16.dp))
    }

/** The cue while [more] is below, at a height that is always there, so that nothing moves as the end is reached. */
@Composable
internal fun MoreBelow(more: () -> Boolean) =
    Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.TopCenter) {
        if (more()) MoreBelow()
    }
