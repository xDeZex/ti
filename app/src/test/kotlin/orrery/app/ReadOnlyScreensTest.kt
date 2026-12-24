package orrery.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import kotlin.test.assertTrue
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementNames
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.annotation.Config
import orrery.app.ui.galaxy.tapped
import orrery.app.ui.table.midRound
import orrery.app.ui.timer.timed as timedGame
import orrery.game.agenda.Choice
import orrery.game.event.PhaseEntered
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.activeSeat
import orrery.game.round.finishStep
import orrery.game.score.secretObjectives
import orrery.game.score.toggleScore
import orrery.game.score.unrevealed
import orrery.game.setup.setFaction
import orrery.game.sheet.gainPlanet
import orrery.game.sheet.gainRelic
import orrery.game.sheet.gainTech
import orrery.game.sheet.setNote
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.CLEO
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.claim
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rider
import orrery.testkit.styx
import orrery.testkit.vote

/** What can be shown of a game that is only looked at, and what is opened on it to read more. */
private data class Look(
    val name: String,
    val play: () -> Script,
    val screen: Screen.InGame,
    val look: TableLook = TableLook(),
    val then: ComposeContentTestRule.() -> Unit = {},
)

/** What a tap may still do: lead somewhere else, or change the view. Anything else that takes one would only act. */
private val LEADS = setOf(
    "Now", "Score", "Players", "Tools", "Back", "Close", "All games", "More",
    "Table view", "Combat odds", "Rules", "Reference", "Laws", "Expedition", "Timeline", "Timer", "Seats",
    "More times",
    "Leave table view", "Stand", "Flat", "Turn the middle", "Shift the seats", "Day", "Night",
    "Acts", "Summary", "Share as image", "Game summary", "Score objectives", "Checklist", "Several devices",
)

private val NAMES = listOf("Anna", "Ben", "Cleo", "Dan", "Eve", "Finn")

private fun SemanticsNode.words(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

private fun SemanticsNode.onlyReads(): Boolean {
    if (SemanticsActions.SetText in config) return false
    val words = words()
    // A player's row, which opens their sheet or ledger.
    val seat = config.getOrNull(SemanticsProperties.Role) == Role.Button &&
        SemanticsProperties.Selected in config && words.any { it in NAMES }
    return seat || words.any { it in LEADS || it.endsWith(": secret objective") }
}

/** Every screen of a game, in what it can show: whatever takes a tap there must still do something. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = PHONE)
open class ReadOnlyScreensTest(private val name: String) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `nothing that takes a tap would only act`() {
        val sight = everyLook().getValue(name)
        val device = Device()
        device.start(sight.play(), sight.screen).chooseTable(sight.look)
        device.damageOpenGame()
        val app = device.start()
        compose.setContent { Shell(app) }
        compose.waitForIdle()
        sight.then(compose)
        compose.waitForIdle()

        val dead = compose.onAllNodes(hasClickAction() or hasSetTextAction()).fetchSemanticsNodes()
            .filter { SemanticsProperties.Disabled !in it.config && !it.onlyReads() }
            .map { it.words().joinToString(" | ") }

        assertTrue(dead.isEmpty(), dead.joinToString("\n"))
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun names(): List<String> = everyLook().keys.toList()
    }
}

@Config(qualifiers = TABLET)
class ReadOnlyScreensTabletTest(name: String) : ReadOnlyScreensTest(name)

@OptIn(ExperimentalSerializationApi::class)
private fun everyLook(): Map<String, Look> = Screen.serializer().descriptor.getElementDescriptor(1).elementNames
    .map { checkNotNull(Navigator.read("""[{"type":"$it"}]""")).single() }
    .filterIsInstance<Screen.InGame>()
    .flatMap { screen -> looks(screen).map { "$screen: ${it.name}" to it } }
    .toMap()

/** Without an `else`, so that a new screen does not compile until it says what it can show. */
private fun looks(screen: Screen.InGame): List<Look> = when (screen) {
    Screen.Now -> now()

    Screen.Score -> score()

    Screen.Players -> listOf(
        Look("the seats", ::full, screen),
        Look("a sheet", ::full, screen) { openSeat("Anna") },
    )

    Screen.Tools -> listOf(Look("the tools", ::full, screen))

    Screen.Seats -> listOf(
        Look("the seats", ::full, screen),
        Look("an open seat", ::full, screen) { openSeat("Anna") },
    )

    Screen.Table -> table()

    Screen.Laws -> listOf(Look("one in play", ::full, screen))

    Screen.Devices -> listOf(Look("alone", ::full, screen))

    Screen.Frontier -> listOf(
        Look("a slice claimed", ::full, screen),
        Look("a roll due", { game(ruleset = EDGE_GAME) { claim(ANNA, "resources") } }, screen),
    )

    Screen.Timeline -> listOf(
        Look("acts", ::full, screen),
        Look("the summary", ::full, screen) { press("Summary") },
    )

    Screen.Timer -> listOf(
        Look("without a timer", ::full, screen),
        Look("the times and banks", { timedGame() }, screen) { press("More times") },
    )

    // None is given a way to act on the game: what is set there is the question, and a battle is its own.
    Screen.Combat, Screen.Fight, Screen.Reference -> emptyList()
}

private fun ComposeContentTestRule.press(text: String) = onNode(hasText(text) and hasClickAction()).tapped()

/** A tablet shows the first seat's sheet from the start, where a tap on its row changes nothing. */
private fun ComposeContentTestRule.openSeat(name: String) =
    onAllNodes(hasText(name) and hasClickAction()).onFirst().tapped()

private fun ComposeContentTestRule.openSecrets() = onNode(hasContentDescription("Anna: secret objective")).tapped()

/** A game with something in every place: sheets, a law, points, cards face up, a slice and Styx. */
private fun full(play: Script.() -> Unit = {}) = game(seats = 3, ruleset = EDGE_GAME.copy(pok = true)) {
    val sol = CATALOG.factions.single { it.name == "The Federation of Sol" }.id
    act { setFaction(ANNA, sol) }
    act { gainPlanet(ANNA, setup.ruleset.planets().first().id) }
    act { gainTech(ANNA, setup.ruleset.technologies().first().id) }
    act { gainRelic(ANNA, setup.ruleset.relics().first().id) }
    act { setNote(ANNA, "Owes Ben a favour") }
    repeat(2) { reveal(state.unrevealed().first().id) }
    score(ANNA, state.score.revealed.first())
    act { toggleScore(ANNA, secretObjectives().first().id) }
    addPoints(BEN, "custodians")
    styx(BEN)
    claim(ANNA, "resources")
    agendaPhase()
    openCard("minister_war")
    resolve(Choice.Player(BEN))
    act { listOf(PhaseEntered(Phase.Action)) }
    play()
}

private fun inStatus(steps: Int) = full {
    everyonePasses()
    StatusStep.entries.take(steps).forEach { step -> act { finishStep(step) } }
}

private fun inAgenda(play: Script.() -> Unit = {}) = game(seats = 3) {
    agendaPhase()
    play()
}

private fun aBallot() = inAgenda {
    openAgenda("Test motion")
    rider(CLEO, Choice.For, bars = true)
    vote(Choice.For, 3)
}

private fun picking() = game(seats = 3, startIn = Phase.Strategy) { pick(1, 2) }

private fun picked() = game(seats = 3, startIn = Phase.Strategy) { pick(1, 2, 3, 4, 5, 6) }

private fun secondaries(card: Int) = game(seats = 3, startIn = Phase.Strategy) {
    pick(1, 2, 3, 4, 5, 8)
    startActionPhase()
    val played = state.setup.ruleset.strategyCards().first { it.initiative == card }.id
    while (state.round.picks[played] != state.activeSeat()) endTurn()
    play(card)
    follow(state.setup.seats.map { it.id }.first { it != state.round.strategicAction?.seat })
}

private fun won() = game(seats = 3) {
    points(BEN, 10)
    endGame(BEN)
}

private fun now(): List<Look> {
    fun at(name: String, then: ComposeContentTestRule.() -> Unit = {}, play: () -> Script) =
        Look(name, play, Screen.Now, then = then)
    return listOf(
        at("picks to come") { picking() },
        at("all picked") { picked() },
        at("a turn") { midRound(4) },
        at("the speaker owed") { secondaries(3) },
        at("a card that scores") { secondaries(8) },
        at("scoring") { inStatus(0) },
        at("a secret to read", then = { openSecrets() }) { inStatus(0) },
        at("revealing") { inStatus(1) },
        at("the steps at the table") { inStatus(2) },
        at("no agenda open") { inAgenda() },
        at("agendas decided") {
            inAgenda {
                repeat(2) {
                    openAgenda("Agenda $it")
                    resolve(Choice.For)
                }
            }
        },
        at("a ballot") { aBallot() },
        at("an election") {
            inAgenda {
                openCard("minister_war")
                vote(Choice.Player(BEN), 2)
            }
        },
        at("a result") {
            aBallot().apply {
                vote(Choice.Against, 1)
                vote(Choice.For, 1)
            }
        },
        at("a tie") {
            inAgenda {
                openAgenda("Test motion")
                vote(Choice.For, 2)
                vote(Choice.Against, 2)
                abstain()
            }
        },
        at("a winner") { won() },
    )
}

private fun score() = listOf(
    Look("the board", ::full, Screen.Score),
    Look("a ledger", ::full, Screen.Score) {
        onNode(hasContentDescription(". Anna ", substring = true)).tapped()
    },
    Look("a secret to read", ::full, Screen.Score) { openSecrets() },
    Look("a winner", ::won, Screen.Score),
)

private fun table(): List<Look> {
    val moments = mapOf(
        "a turn" to { midRound(4) },
        "picks to come" to ::picking,
        "scoring" to { inStatus(0) },
        "a ballot" to ::aBallot,
    )
    return listOf("standing" to TableLook(), "flat" to TableLook(flat = true)).flatMap { (lies, look) ->
        moments.map { (name, play) -> Look("$lies, $name", play, Screen.Table, look) }
    }
}
