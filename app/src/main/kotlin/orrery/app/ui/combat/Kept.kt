package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import orrery.combat.Side

/** A short stand-in for [value] that another process can compare: equal data has the same, whatever the objects. */
internal fun markOf(value: Any?): Int = value.toString().hashCode()

/**
 * State that also comes back after the app was killed in the background, but only while [of] is still what it was: what
 * was chosen for one moment of a battle means nothing at another. [inputs] are those of [rememberSaveable].
 *
 * @param write the value as something small that can be saved
 */
@Composable
internal fun <T> rememberKept(
    of: Any,
    vararg inputs: Any,
    write: (T) -> Any,
    read: (Any) -> T,
    initial: () -> T,
): MutableState<T> = rememberSaveable(
    *inputs,
    saver = Saver<MutableState<T>, Any>(
        save = { arrayListOf(markOf(of), write(it.value)) },
        restore = { saved ->
            val (mark, value) = saved as List<*>
            if (mark == markOf(of)) mutableStateOf(read(checkNotNull(value))) else null
        },
    ),
) { mutableStateOf(initial()) }

/** Numbers that were saved as a list. */
internal fun numbers(saved: Any?): Set<Int> = (saved as List<*>).map { it as Int }.toSet()

/** The same for ships or dice of one side. */
internal fun savedSide(side: Side, numbers: Set<Int>): Any = arrayListOf(side.name, ArrayList(numbers))

internal fun <T> ofSide(saved: Any, of: (Side, Set<Int>) -> T): T {
    val (side, numbers) = saved as List<*>
    return of(Side.valueOf(side as String), numbers(numbers))
}
