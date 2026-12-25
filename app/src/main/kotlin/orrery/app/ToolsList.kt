package orrery.app

import androidx.compose.ui.graphics.vector.ImageVector
import orrery.app.ui.design.OrreryIcons
import orrery.app.ui.design.countdown
import orrery.app.ui.tools.Tool
import orrery.app.ui.tools.ToolGroup
import orrery.game.agenda.laws
import orrery.game.frontier.expedition

/** The rows of Tools. Their names are what tests and scripts tap; the support says how things stand. */
internal fun tools(session: SessionState, shared: SharingState, navigator: Navigator): List<ToolGroup> {
    fun tool(icon: ImageVector, name: String, support: String, screen: Screen.InGame) =
        Tool(icon, name, support) { navigator.open(screen) }

    val game = session.game
    val laws = game.laws().size
    val expedition = if (session.ruleset.hasExpedition) {
        val slices = game.expedition()
        val claimed = slices.count { it.claimant != null }
        tool(OrreryIcons.Expedition, "Expedition", "$claimed of ${slices.size} slices claimed", Screen.Frontier)
    } else {
        null
    }
    // With Thunder's Edge they stand on the Expedition screen.
    val inPlay = session.ruleset.galacticEventsInPlay().size
    val events = tool(OrreryIcons.Galaxy, GALACTIC_EVENTS, "$inPlay in play", Screen.Frontier)
        .takeIf { expedition == null && inPlay > 0 }
    val timer = game.clock.timer.rules
        ?.let { "${countdown(it.turn)} a turn, bank ${countdown(it.bank)}" } ?: "Off"
    return listOf(
        // Both are set up as the table sits down, so they stand first, in sight without scrolling.
        ToolGroup(
            null,
            listOf(
                tool(OrreryIcons.Table, "Table view", "Put the turn in the middle of the table", Screen.Table),
                tool(OrreryIcons.Devices, "Several devices", shared.inWords() ?: "Only on this device", Screen.Devices),
            ),
        ),
        ToolGroup(
            "Look up",
            listOf(
                tool(OrreryIcons.Combat, "Combat", "Fight a battle out", Screen.Combat),
                tool(OrreryIcons.Odds, "Odds", "What is likely, if you want to know", Screen.Odds),
                tool(OrreryIcons.Rules, "Reference", "Rules, cards and factions", Screen.Reference),
                tool(OrreryIcons.Laws, "Laws", if (laws == 0) "None in play" else "$laws in play", Screen.Laws),
            ),
        ),
        ToolGroup(
            "This game",
            listOfNotNull(
                expedition,
                events,
                tool(OrreryIcons.Timeline, "Timeline", "What happened, corrections and the summary", Screen.Timeline),
                tool(OrreryIcons.Timer, "Timer", timer, Screen.Timer),
                tool(OrreryIcons.Seats, "Seats", "Players and game options", Screen.Seats),
            ),
        ),
        ToolGroup(
            null,
            listOf(Tool(OrreryIcons.Games, "All games", "Back to Home; this game is kept", navigator::home)),
        ),
    )
}
