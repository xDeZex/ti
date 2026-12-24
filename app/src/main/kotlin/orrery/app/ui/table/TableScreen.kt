package orrery.app.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.Problem
import orrery.app.ui.design.Remedy
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.TimerStrip
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.rememberHandover
import orrery.app.ui.design.rememberTimer
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.turnId
import orrery.game.score.isOver
import orrery.store.Clock
import orrery.store.TableLook
import orrery.store.Theme

/** The least window with room for a middle between the seats. */
private val FlatWidth = 360.dp
private val FlatHeight = 560.dp

/**
 * Fills the window: the table view has no navigation around it, so it shows the file's problem and the undo bar
 * itself. A pause covers the game. While somebody has the turn it shows the turn; [panel], the phase's own panel,
 * takes its place whenever there is something else to do. A window too small to lie flat stands, whatever [look] says.
 * [remedy] is what can be done about the problem. [clock] is for the time per seat, [theme] and [onTheme] for the switch against lamp glare.
 */
@Composable
fun TableScreen(
    session: SessionState,
    onAct: (Command) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    clock: Clock,
    theme: Theme,
    onTheme: (Theme) -> Unit,
    look: TableLook,
    onLook: (TableLook) -> Unit,
    onBack: () -> Unit,
    remedy: Remedy? = null,
    panel: @Composable () -> Unit,
) = Window {
    val game = session.game
    val now = rememberNow(clock, game)
    val timer = rememberTimer(clock, game)
    val paused = game.clock.paused && !game.isOver() && !session.readOnly
    val problem = @Composable {
        session.problem?.let { Problem(it, Modifier.fillMaxWidth().padding(16.dp), remedy) }
        Unit
    }
    // A read-only game drops every act, so it offers no way to take one back.
    val undoBar = @Composable { if (!session.readOnly) UndoBar(session.undo, session.redo, onUndo, onRedo) }
    // The next player's button stands where the last one's stood, so a second tap must not act for them.
    val moving = rememberHandover(game.moment()).moving
    val onTurn = { command: Command -> if (!moving) onAct(command) }
    // Turning by hand moves the flat view's middle away from the active player only until the turn moves on.
    val turnWhenMoved = remember(game.activeSeat()) { look.turn }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxWidth >= FlatWidth && maxHeight >= FlatHeight
        val flat = look.flat && room
        val controls = @Composable { way: Boolean, rest: Boolean ->
            Controls(game, onAct, theme, onTheme, look, onLook, onBack, room, way, rest)
        }
        val inside = Modifier.fillMaxSize().safeDrawingPadding()
        if (flat && game.isTurn() && !paused) {
            Box(inside) {
                FlatView(game, now, timer, onTurn, look.shift, look.turn - turnWhenMoved, controls, problem, undoBar)
            }
        } else {
            Rotated(if (flat) look.turn else 0, inside) {
                // Turned sideways it has another width.
                Window {
                    Column {
                        // The turn shows its clock itself, and a pause covers it.
                        val strip = @Composable {
                            if (!paused && !game.isTurn()) {
                                TimerStrip(timer, large = true, onAct, pausable = false)
                            }
                        }
                        TableBar(game, now, paused, strip) { controls(true, true) }
                        problem()
                        Box(Modifier.weight(1f)) {
                            when {
                                paused -> PausedView(onAct)
                                game.isTurn() -> StandView(game, now, timer, onTurn)
                                else -> panel()
                            }
                        }
                        undoBar()
                    }
                }
            }
        }
    }
}

/** Somebody has the turn, and no strategy card waits for the others to answer it. */
private fun GameState.isTurn() = activeSeat() != null && round.strategicAction == null

/** Whose turn it is, and what it waits for. */
private fun GameState.moment(): List<Any?> = listOf(round.phase, activeSeat(), turnId(), round.strategicAction?.card)
