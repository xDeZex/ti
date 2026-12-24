package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import orrery.app.ui.design.rememberTick

/**
 * Each of the [calls] that comes while the app can be seen is felt, unless the system's own setting is against it, or
 * something else that is felt [takesOver].
 */
@Composable
internal fun TickOnCall(calls: StateFlow<Call?>, takesOver: suspend () -> Boolean = { false }) {
    val tick by rememberUpdatedState(rememberTick())
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(calls, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // One from before the app came to the front is not news to whoever opened it.
            var last = calls.value?.key
            calls.map { it?.key }.distinctUntilChanged().collectLatest { key ->
                if (key == null || key == last) return@collectLatest
                last = key
                if (!takesOver()) tick()
            }
        }
    }
}
