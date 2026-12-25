package orrery.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import orrery.app.ui.design.BarActs
import orrery.app.ui.design.Destinations
import orrery.app.ui.design.LocalBarActs
import orrery.app.ui.design.LocalLow
import orrery.app.ui.design.LocalRail
import orrery.app.ui.design.MenuAct
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.Problem
import orrery.app.ui.design.Remedy
import orrery.app.ui.design.StageBar
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.UndoBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.isCrowded
import orrery.game.log.GameState
import orrery.game.round.Phase
import orrery.game.score.custodiansTaken
import orrery.game.score.isOver

private val DESTINATIONS =
    listOf("Now" to Screen.Now, "Score" to Screen.Score, "Players" to Screen.Players, "Tools" to Screen.Tools)

/**
 * What stands around every screen of a game but the table view: where the evening is on top, or the way back from a
 * tool, and the undo bar and the four destinations below. What the keyboard leaves of the height is for the field and
 * what it finds.
 *
 * @param destination the one that is marked: [screen] itself, or what the tool on it was opened from
 * @param timer the countdown, and what else goes on now, under the bar on top, or in it where the window is low
 * @param remedy what can be done about the session's problem
 * @param waiting a tap here has not been answered by the device that shares the game
 * @param pause stops or starts the clocks, from the bar of every destination; null where that is offered elsewhere
 * @param onOpen opens a tool from Now's bar, so that back returns to Now
 * @param onHome leaves the game for Home, from Now's bar
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameFrame(
    session: SessionState,
    screen: Screen.InGame,
    onSwitch: (Screen.InGame) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    destination: Screen.Destination = screen as? Screen.Destination ?: Screen.Tools,
    pause: MenuAct? = null,
    onOpen: (Screen.InGame) -> Unit = {},
    onHome: () -> Unit = {},
    onBack: () -> Unit = {},
    timer: @Composable () -> Unit = {},
    remedy: Remedy? = null,
    waiting: Boolean = false,
    content: @Composable () -> Unit,
) {
    val destinations = @Composable {
        val selected = DESTINATIONS.indexOfFirst { it.second == destination }
        Destinations(DESTINATIONS.map { it.first }, selected) { onSwitch(DESTINATIONS[it].second) }
    }
    val bar = remember { BarActs() }
    Window {
        val rail = LocalRail.current
        val typing = WindowInsets.isImeVisible
        // A low window has no height left over for a bar while the keyboard is up.
        val crowded = isCrowded()
        Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (rail) destinations()
            Column(Modifier.weight(1f)) {
                val top = @Composable { TopOfGame(session.game, screen, bar, pause, onOpen, onHome, onBack) }
                if (LocalLow.current) {
                    if (!crowded) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { top() }
                            timer()
                        }
                    }
                } else {
                    top()
                    timer()
                }
                session.problem?.let { Problem(it, Modifier.fillMaxWidth().padding(16.dp), remedy) }
                Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalBarActs provides bar, content = content) }
                if (waiting && !session.readOnly) Waiting()
                if (!typing) Steps(session, screen, bar, onUndo, onRedo)
                if (!rail && !typing) destinations()
            }
        }
    }
}

/** Where the eye goes to see whether a tap counted. */
@Composable
private fun Waiting() = Text(
    "Waiting for the other device…",
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyLarge,
)

/**
 * The undo bar. On the battle it is the battle's own step back, so that nothing of the game is taken back from there;
 * that changes no file, and so it also stands in a game that can only be looked at.
 */
@Composable
private fun Steps(session: SessionState, screen: Screen.InGame, bar: BarActs, onUndo: () -> Unit, onRedo: () -> Unit) {
    val names = session.game.setup.seats.map { it.name }
    if (screen == Screen.Fight) {
        val step = bar.steps
        UndoBar(
            step?.undo,
            redo = null,
            onUndo = { step?.onUndo?.invoke() },
            onRedo = {},
            names = names,
            theirs = false,
        )
    } else if (!session.readOnly) {
        UndoBar(session.undo, session.redo, onUndo, onRedo, names = names)
    }
}

/** Every screen says the round and the phase: a destination in the stage bar, a tool under its title. */
@Composable
private fun TopOfGame(
    game: GameState,
    screen: Screen.InGame,
    bar: BarActs,
    pause: MenuAct?,
    onOpen: (Screen.InGame) -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
) {
    val round = game.round.number
    val phase = game.round.phase
    val title = toolTitle(screen, game)
    if (title != null) {
        TopBar(title, onBack, support = "Round $round · ${phase.name}", actions = bar.acts)
    } else {
        val phases = stagePhases(game)
        StageBar(
            round = round,
            phases = phases.map { it.name },
            current = phases.indexOf(phase),
            note = "Paused".takeIf { game.clock.paused && !game.isOver() },
            actions = if (screen == Screen.Now) lookUps(pause, onOpen, onHome) else listOfNotNull(pause),
        )
    }
}

/** The stops of the round in the stage bar: before the custodians are taken it has no agenda to lead to. */
internal fun stagePhases(game: GameState): List<Phase> =
    Phase.entries.filter { it != Phase.Agenda || game.round.phase == it || game.custodiansTaken() }

/** What the table reaches for in the middle of a turn, one tap from Now. */
private fun lookUps(pause: MenuAct?, onOpen: (Screen.InGame) -> Unit, onHome: () -> Unit) = listOfNotNull(
    MenuAct("Table view", OrreryIcons.Table) { onOpen(Screen.Table) },
    MenuAct("Combat", OrreryIcons.Combat) { onOpen(Screen.Combat) },
    MenuAct("Rules", OrreryIcons.Rules) { onOpen(Screen.Reference) },
    // Where a mistake is noticed is usually here, and what puts it right is there.
    MenuAct("Timeline", OrreryIcons.Timeline) { onOpen(Screen.Timeline) },
    pause,
    MenuAct("All games", OrreryIcons.Games) { onHome() },
)

/** The name of the Expedition screen in a game that has events and no expedition. */
internal const val GALACTIC_EVENTS = "Galactic events"

/** Null for a destination, and for the table view, which has no frame. */
private fun toolTitle(screen: Screen.InGame, game: GameState): String? = when (screen) {
    Screen.Combat -> "Combat"
    Screen.Odds -> "Odds"
    Screen.Fight -> "Battle"
    Screen.Reference, is Screen.FactionEntry -> "Reference"
    Screen.Laws -> "Laws"
    Screen.Frontier -> if (game.setup.ruleset.hasExpedition) "Expedition" else GALACTIC_EVENTS
    Screen.Timeline -> "Timeline"
    Screen.Timer -> "Timer"
    Screen.Seats -> "Seats"
    Screen.Devices -> "Several devices"
    Screen.Now, Screen.Score, Screen.Players, Screen.Tools, Screen.Table -> null
}
