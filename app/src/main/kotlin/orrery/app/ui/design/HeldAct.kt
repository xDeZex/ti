package orrery.app.ui.design

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import orrery.game.event.GameEvent
import orrery.game.log.Advice
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.log.advise
import orrery.game.score.meanTheSameAs

private const val MOVED = "The game changed while you were deciding, so nothing was done."

/**
 * The open game, as a sheet that holds an act back needs it.
 *
 * @property game the game as it is now, which can be ahead of what is drawn; null once it takes no acts
 * @property others whether another device can act in it
 * @property tell shows the players a sentence until the next act
 */
class Table(val game: () -> GameState?, val others: () -> Boolean, val tell: (String) -> Unit)

/** Null where nobody but this device is heard of. */
val LocalTable = compositionLocalOf<Table?> { null }

/** An act held back, what it would do to [game], and what speaks against that. */
class Held(val command: Command, val events: List<GameEvent>, val advice: List<Advice>, val game: GameState)

/**
 * The one act that waits under an advice sheet. It waits for the game it was asked of. When another device can act and
 * does, it is worked out again: it goes on waiting if it comes to the same, and is otherwise dropped and said to be. A
 * change on this device alone drops it without a word.
 */
@Stable
class HeldAct(private val advise: (GameState, List<GameEvent>) -> List<Advice> = ::advise) {
    var held by mutableStateOf<Held?>(null)
        private set

    /** False when nothing speaks against [command] in [game], so that it can be done at once. */
    fun hold(command: Command, game: GameState): Boolean {
        val events = game.command()
        val against = advise(game, events)
        if (against.isNotEmpty()) held = Held(command, events, against, game)
        return against.isNotEmpty()
    }

    fun drop() {
        held = null
    }

    /** Brings the act that waits up to the game as it is now. */
    fun follow(table: Table) {
        val was = held ?: return
        val now = table.game()
        if (now === was.game) return
        held = null
        if (now == null || !table.others()) return
        val events = was.command(now)
        if (events.meanTheSameAs(was.events) && advise(now, events) == was.advice) {
            held = Held(was.command, events, was.advice, now)
        } else {
            table.tell(MOVED)
        }
    }

    /** For "Anyway": the act, if it still is what the sheet said. It is taken, so that a second tap finds nothing. */
    fun take(table: Table): Command? {
        follow(table)
        return held?.command.also { drop() }
    }

    /** What the act was asked from is gone, and the act with it. Says so if another's act is why. */
    fun abandon(table: Table) {
        val was = held ?: return
        drop()
        val now = table.game()
        if (now != null && now !== was.game && table.others()) table.tell(MOVED)
    }
}
