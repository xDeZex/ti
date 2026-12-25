package orrery.app.ui.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import orrery.app.SessionState
import orrery.app.ui.design.Faces
import orrery.app.ui.design.LocalExpanded
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.Problem
import orrery.app.ui.design.Remedy
import orrery.app.ui.design.Rotated
import orrery.app.ui.design.TimerStrip
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.isCrowded
import orrery.app.ui.design.rememberGuard
import orrery.app.ui.design.rememberTimer
import orrery.app.ui.design.sideMargin
import orrery.game.SeatId
import orrery.game.agenda.voter
import orrery.game.clock.onTheMove
import orrery.game.clock.pausedForBattle
import orrery.game.log.Command
import orrery.game.log.GameState
import orrery.game.round.activeSeat
import orrery.game.round.speaker
import orrery.game.round.turnId
import orrery.game.score.isOver
import orrery.game.score.standings
import orrery.game.setup.isEliminated
import orrery.store.Clock
import orrery.store.TableLook
import orrery.store.Theme

/**
 * Fills the window: the table view has no navigation around it, so it shows the file's problem and the undo bar
 * itself. A pause covers the game. While somebody has the turn it shows the turn; [panel], the phase's own panel,
 * takes its place whenever there is something else to do. A window too small to lie flat stands, whatever [look] says.
 * [remedy] is what can be done about the problem. [clock] is for the time per seat, [theme] and [onTheme] for the switch against lamp glare.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    onScore: () -> Unit,
    onCombat: () -> Unit,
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
    val undoBar = @Composable {
        val names = game.setup.seats.map { it.name }
        if (!session.readOnly) UndoBar(session.undo, session.redo, onUndo, onRedo, names = names)
    }
    // The next player's button stands where the last one's stood, so a second tap must not act for them.
    val busy = rememberGuard(game.moment())
    val onTurn = { command: Command -> if (!busy) onAct(command) }
    // Turning by hand moves the flat view's middle away from whoever has to act only until another has to.
    val actor = game.waitedFor()
    val turnWhenMoved = remember(actor) { look.turn }
    val byHand = look.turn - turnWhenMoved
    // Outside the turns no seats are drawn, so a shift of them shows nothing: while it is done, the ring stands there.
    var seating by remember(actor, game.moment()) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = hasRoomToLieFlat(maxWidth, maxHeight)
        val flat = look.flat && room
        // Asked here, since a tablet that is turned sideways below is no wider than a phone.
        val flatPhone = flat && !LocalExpanded.current
        val controls = @Composable { way: Boolean, rest: Boolean, tight: Boolean ->
            val change = { new: TableLook ->
                if (new.shift != look.shift && !game.isTurn()) seating = true
                onLook(new)
            }
            Controls(game, onAct, theme, onTheme, look, change, onBack, onScore, onCombat, room, way, rest, tight)
        }
        val inside = Modifier.fillMaxSize().safeDrawingPadding()
        val done = { seating = false }.takeIf { seating }
        if (flat && (game.isTurn() || done != null) && !paused) {
            BoxWithConstraints(inside) {
                Faces(turnsToFace(game, actor, look.shift, wide = maxWidth >= maxHeight))
                if (done != null) BackHandler(onBack = done)
                FlatView(game, now, timer, onTurn, look.shift, byHand, controls, problem, undoBar, actor, done)
            }
        } else {
            BoxWithConstraints(inside) {
                val wide = maxWidth >= maxHeight
                val faces = if (flat) turnsToFace(game, actor, look.shift, wide) + byHand else 0
                Faces(faces)
                Rotated(faces, Modifier.fillMaxSize()) {
                    // Turned sideways it has another width.
                    Window {
                        Column {
                            // The turn shows its clock itself, and a pause covers it.
                            val strip = @Composable {
                                if (!paused && !game.isTurn()) {
                                    TimerStrip(timer, large = true, onAct, pausable = false)
                                }
                            }
                            // The keyboard's room is for the field and what it finds.
                            if (!isCrowded()) {
                                TableBar(game, now, paused, strip) {
                                    controls(true, true, LocalLow.current || flatPhone)
                                }
                            }
                            problem()
                            // The turn has the points beside it, and a low window has no line to spare.
                            val between = !paused && !game.isTurn() && !game.isOver()
                            if (between && !LocalLow.current) Points(game)
                            Box(Modifier.weight(1f)) {
                                when {
                                    paused -> PausedView(game.pausedForBattle, onAct)
                                    game.isTurn() -> StandView(game, timer, onTurn)
                                    else -> panel()
                                }
                            }
                            if (!WindowInsets.isImeVisible) undoBar()
                        }
                    }
                }
            }
        }
    }
}

/** Somebody has the turn, and no strategy card waits for the others to answer it. */
private fun GameState.isTurn() = activeSeat() != null && round.strategicAction == null

/**
 * Who the table waits for: whoever has the turn, the pick or the vote, and else the speaker, who turns up the next
 * card and reads the agendas. Nobody once the game is over.
 */
private fun GameState.waitedFor(): SeatId? = if (isOver()) null else onTheMove() ?: voter() ?: speaker()

/** Whose turn it is, and what it waits for. */
private fun GameState.moment(): List<Any?> = listOf(round.phase, activeSeat(), turnId(), round.strategicAction?.card)

/** Who leads and how far it is to the end, in one line. The eliminated are not in the race. */
@Composable
private fun Points(state: GameState) {
    val points = state.standings()
        .filterNot { state.isEliminated(it.seat.id) }
        .joinToString(" · ") { "${it.seat.name} ${it.points}" }
    val type = MaterialTheme.typography
    Text(
        "To ${state.setup.ruleset.config.vpTarget}: $points",
        Modifier.padding(horizontal = sideMargin(), vertical = 4.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = if (LocalExpanded.current) type.headlineMedium else type.titleMedium,
    )
}
