package orrery.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import orrery.game.GameId

/** What was entered and opened on the screens of a game that lie under the visible one. */
internal class Kept(
    private val states: SaveableStateHolder,
    private val name: String,
    private val tops: MutableIntState,
) {
    /** The visible screen starts again at its top. */
    fun toTop() {
        tops.intValue++
    }

    /** The visible screen, as it was left when what lay over it has gone. */
    @Composable
    fun Screen(content: @Composable () -> Unit) =
        states.SaveableStateProvider(name) { key(tops.intValue) { content() } }
}

/** [Navigator.visits], counted on when the app starts again and its navigator is a new one, which counts from 0. */
private class Visits(private var count: Int = 0) {
    private var navigator: Navigator? = null
    private var seen = 0

    fun upTo(now: Navigator): Int {
        if (now === navigator) count += now.visits - seen
        navigator = now
        seen = now.visits
        return count
    }

    companion object {
        val Saver = Saver<Visits, Int>({ it.count }, { Visits(it) })
    }
}

/**
 * A screen that back has left, or that a destination was gone to from, is forgotten; but Now is not, so that a vote half
 * entered survives a look at the players.
 */
@Composable
internal fun rememberKept(game: GameId, navigator: Navigator): Kept {
    val states = rememberSaveableStateHolder()
    val visit = rememberSaveable(saver = Visits.Saver) { Visits() }.upTo(navigator)
    val keys = navigator.screens.mapIndexed { depth, screen ->
        if (screen == Screen.Now) "${game.value} Now" else "${game.value} $visit $depth $screen"
    }
    val known = remember { mutableSetOf<String>() }
    LaunchedEffect(keys) {
        (known - keys.toSet()).forEach(states::removeState)
        known.clear()
        known += keys
    }
    // Out here, because Table view takes the frame of the other screens away.
    // Now has its own, as what is kept under one count is not found under another.
    val topsOfNow = rememberSaveable { mutableIntStateOf(0) }
    val tops = rememberSaveable { mutableIntStateOf(0) }
    return Kept(states, keys.last(), if (navigator.screens.last() == Screen.Now) topsOfNow else tops)
}
