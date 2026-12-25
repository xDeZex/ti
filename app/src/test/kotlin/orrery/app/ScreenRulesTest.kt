package orrery.app

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementNames
import okio.Path.Companion.toPath
import okio.buffer
import okio.sink
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.ui.agenda.withNekro
import orrery.app.ui.archive.finished
import orrery.app.ui.archive.running
import orrery.app.ui.archive.save
import orrery.app.ui.combat.Course
import orrery.app.ui.combat.awaitOdds
import orrery.app.ui.galaxy.MAP_STRING
import orrery.app.ui.galaxy.finishDraft
import orrery.app.ui.galaxy.hasNode
import orrery.app.ui.galaxy.openDraft
import orrery.app.ui.galaxy.openGalaxy
import orrery.app.ui.galaxy.pickFirst
import orrery.app.ui.table.midRound
import orrery.app.ui.timeline.ACT
import orrery.app.ui.timeline.summaryGame
import orrery.app.ui.timer.following
import orrery.app.ui.timer.timed
import orrery.app.update.UpdateState
import orrery.app.update.release
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.combat.Side
import orrery.game.agenda.Choice
import orrery.game.clock.AWAY_AFTER
import orrery.game.clock.TimerRules
import orrery.game.clock.pauseClock
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.unrevealed
import orrery.game.sheet.gainPlanet
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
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
import orrery.testkit.rollFracture
import orrery.testkit.tech
import orrery.testkit.vote

/**
 * What a screen shows at one time. [app] is how it got there, where the system's file picker is the one given, and
 * [then] what is done on it.
 *
 * @param rests false where docs/UX.md lets brass stand elsewhere than in the dock
 * @param lookedUp nothing is to be done here, so there is no brass
 */
private data class Sight(
    val name: String,
    val app: (Picker) -> AppState,
    val update: UpdateState = UpdateState.Idle,
    val rests: Boolean = true,
    val lookedUp: Boolean = false,
    val sharing: SharingState = SharingState.Alone(),
    val claims: Claims = Claims(),
    val then: ComposeContentTestRule.() -> Unit = {},
)

/** The rules of docs/UX.md that a program can judge on any screen, on every screen in all it can show. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
open class ScreenRulesTest(private val name: String) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `one brass button in its place, every control in a group, every icon labelled`() {
        val sight = everySight().getValue(name)
        val picker = Picker()
        val app = sight.app(picker)
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                Shell(app, sight.update, sharing = FakeSharing(sight.sharing, sight.claims))
            }
        }
        compose.waitForIdle()
        sight.then(compose)
        compose.waitForIdle()
        compose.assertScreenRules()
        compose.assertIconsLabelled()
        if (sight.lookedUp) compose.assertNoBrass()
        if (sight.rests) compose.assertBrassStandsStill()
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun names(): List<String> = everySight().keys.toList()
    }
}

/** The same on a tablet, where panes stand side by side. */
@Config(qualifiers = TABLET)
class ScreenRulesTabletTest(name: String) : ScreenRulesTest(name)

private fun everySight(): Map<String, Sight> = everyScreen().flatMap { screen ->
    sights(screen).also { check(it.isNotEmpty()) { "$screen is not looked at" } }.map { "$screen: ${it.name}" to it }
}.toMap()

/** By the names they are saved under, which every screen must have: a list by hand could miss a new one. */
@OptIn(ExperimentalSerializationApi::class)
private fun everyScreen(): List<Screen> = Screen.serializer().descriptor.getElementDescriptor(1).elementNames
    .map(::screenNamed)

/** Without an `else`, so that a new screen does not compile until it says what it can show. */
private fun sights(screen: Screen): List<Sight> = when (screen) {
    Screen.Home -> home()

    Screen.About -> about()

    Screen.Setup -> setup()

    Screen.Archive -> archive().map { it.copy(lookedUp = true) }

    Screen.Galaxy -> maps().map { it.copy(lookedUp = true) } + drafts()

    Screen.Library -> reference(outside(screen)).map { it.copy(lookedUp = true) }

    Screen.Battle -> combat(outside(screen)).map { it.copy(lookedUp = true) }

    Screen.HomeOdds -> odds(outside(screen)).map { it.copy(lookedUp = true) }

    Screen.Skirmish -> fight(outside(Screen.Battle))

    Screen.Now -> strategy() + turns() + claimed() + secondaries() + status() + agenda() + ballots() + results() +
        overNow() + timed(Screen.Now) + besideABattle()

    Screen.Score -> (score() + timed(Screen.Score)).map { it.copy(lookedUp = true) }

    Screen.Players -> players().map { it.copy(lookedUp = true) }

    Screen.Tools -> tools().map { it.copy(lookedUp = true) }

    Screen.Seats -> seats()

    Screen.Table -> table() + timed(Screen.Table)

    Screen.Combat -> (combat(inGame(Screen.Combat)) + sharedOdds()).map { it.copy(lookedUp = true) }

    Screen.Odds -> odds(inGame(Screen.Odds)).map { it.copy(lookedUp = true) }

    Screen.Fight -> fight(inGame(Screen.Combat)) + sharedFight()

    Screen.Reference -> reference(inGame(Screen.Reference)).map { it.copy(lookedUp = true) }

    is Screen.FactionEntry -> listOf(Sight("from a sheet", inGame(screen), lookedUp = true))

    Screen.Laws -> laws().map { it.copy(lookedUp = true) }

    Screen.Frontier -> expedition()

    Screen.Timeline -> timeline().map { it.copy(lookedUp = true) }

    Screen.Join -> join()

    Screen.Devices -> devices()

    Screen.Timer -> timer().map { it.copy(lookedUp = true) }
}

// How a screen is reached.

private fun outside(screen: Screen): (Picker) -> AppState = { Device().start().apply { navigator.open(screen) } }

private fun inGame(screen: Screen.InGame, play: () -> Script = { game() }): (Picker) -> AppState =
    { Device().start(play(), screen) }

/** Home with these games saved, the last one played last. */
private fun homeWith(vararg games: Script): AppState = Device().start().apply { games.forEach(::save) }

/** A game with a line this app cannot read, so that it can only be looked at. */
private fun readOnly(screen: Screen.InGame): (Picker) -> AppState = {
    val device = Device()
    device.start(game(), screen)
    device.damageOpenGame()
    device.start()
}

// What is done on it.

/**
 * How every state is entered. Not by touch: what comes when it is ready, such as the odds of a battle, moves what lies
 * around it, and a tap could land beside its target.
 */
private fun SemanticsNodeInteraction.pressed(): SemanticsNodeInteraction {
    // A dock has nothing to scroll.
    runCatching { performScrollTo() }
    return performSemanticsAction(SemanticsActions.OnClick)
}

private fun ComposeContentTestRule.press(text: String) = onNode(hasText(text) and hasClickAction()).pressed()

private fun ComposeContentTestRule.pressDescribed(text: String) = onNodeWithContentDescription(text).pressed()

private fun ComposeContentTestRule.type(field: String, text: String) =
    onNode(hasText(field) and hasSetTextAction()).performTextInput(text)

/** The menu of the first row that has one. */
private fun ComposeContentTestRule.openRowMenu() =
    onAllNodesWithContentDescription("More: ", substring = true).onFirst().pressed()

private fun ComposeContentTestRule.inSheet(text: String) =
    onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog())).pressed()

// Outside a game.

private fun home() = listOf(
    Sight("no game yet", { homeWith() }),
    Sight("a running game", { homeWith(running) }),
    Sight("only a finished game", { homeWith(finished) }),
    Sight("many games and an update", { homeWith(finished, running, running) }, UpdateState.Available(release(57))),
    Sight("after a crash", {
        val device = Device()
        device.start(game()).navigator.home()
        device.start(crashedAt = 1_000)
    }),
    // The running game's card and what stands beside it scroll as one.
).map { it.copy(rests = false) }

private fun about() = mapOf(
    "idle" to UpdateState.Idle,
    "checking" to UpdateState.Checking,
    "up to date" to UpdateState.UpToDate,
    "an update" to UpdateState.Available(release(57, notes = "Faster start")),
    "downloading" to UpdateState.Downloading(release(57), 40),
    "ready to install" to UpdateState.ReadyToInstall(release(57)),
    "installing" to UpdateState.Installing(release(57)),
    "a failed check" to UpdateState.Failed("No connection.", null),
    "a failed download" to UpdateState.Failed("No connection.", release(57)),
).map { (name, update) -> Sight(name, outside(Screen.About), update) } + Sight(
    "ready to install while a game is shared",
    outside(Screen.About),
    UpdateState.ReadyToInstall(release(57)),
    sharing = SharingState.Hosting("K7QM-2XRP", listOf("192.168.1.2:4711"), guests = 1),
)

private fun setup(): List<Sight> {
    val new = outside(Screen.Setup)
    val again = { _: Picker -> homeWith(running).apply { navigator.open(Screen.Setup) } }
    return listOf(
        Sight("untouched", new),
        Sight("the players of last time", again),
        Sight("the players of last time taken", again) { press("Anna, Ben, Cleo") },
        Sight("an open seat", new) { openSeat(1) },
        Sight("a faction to choose", new) {
            openSeat(1)
            pressDescribed("Faction of player 1: none")
        },
        Sight("a checklist", new) {
            openSeat(1)
            pressDescribed("Faction of player 1: none")
            press("The Federation of Sol")
            pressDescribed("Setup checklist of player 1")
        },
        Sight("lots to draw", new) { press("Draw lots") },
        Sight("factions dealt to pick from", new) {
            press("Draw lots")
            press("Pick from 3")
        },
        Sight("events to choose", new) {
            press("Thunder's Edge")
            press("Galactic events: none")
        },
        Sight("advice against eight players", new) { pressDescribed("8 players") },
        Sight("the timer on", new) { press("Turn timer") },
        Sight("every time of the timer", new) {
            press("Turn timer")
            press("More times")
        },
        Sight("filled in by a draft", { homeWith() }) {
            openDraft()
            finishDraft()
            press("Start a game with this draft")
        },
    )
}

private fun archive(): List<Sight> {
    val games = { _: Picker -> homeWith(finished, running).apply { navigator.open(Screen.Archive) } }
    return listOf(
        Sight("empty", outside(Screen.Archive)),
        Sight("games", games),
        Sight("the menu of a game", games) { openRowMenu() },
        Sight("a deleted game and an unreadable one", {
            val device = Device()
            device.start().apply {
                save(finished)
                save(running)
                runBlocking { delete(savedGames().first().id, Dispatchers.Unconfined) }
                device.fileSystem.createDirectories("/files/games/unreadable.jsonl".toPath())
                navigator.open(Screen.Archive)
            }
        }),
        Sight("a longer copy in a file", ::withLongerCopy) { press("Import games") },
    )
}

/** The document the picker gives has one tap more of the game than this device. */
private fun withLongerCopy(picker: Picker): AppState {
    val device = Device()
    val app = device.start().apply { save(running) }
    val id = app.savedGames().single().id
    val document = File.createTempFile("games", ".orrery").apply { deleteOnExit() }
    document.sink().buffer().use { app.export(listOf(id), it) }
    val shorter = document.readLines().dropLast(1).joinToString("") { "$it\n" }
    device.fileSystem.write("/files/games/${id.value}.jsonl".toPath()) { writeUtf8(shorter) }
    picker.picked = Uri.fromFile(document)
    app.navigator.open(Screen.Archive)
    return app
}

private fun maps() = listOf(
    Sight("no map yet", outside(Screen.Galaxy)),
    Sight("a map", { homeWith() }) { openGalaxy(MAP_STRING) },
    Sight("a map with a tile and the pull list", { homeWith() }) {
        openGalaxy(MAP_STRING)
        press("Pull list")
        onNodeWithContentDescription("tile 18", substring = true).pressed()
    },
)

private fun drafts(): List<Sight> {
    fun draft(name: String, then: ComposeContentTestRule.() -> Unit = {}) = Sight("draft, $name", { homeWith() }) {
        openDraft()
        then()
    }

    fun ComposeContentTestRule.changeSeed() {
        press("Start draft")
        pickFirst(5)
        press("Change setup")
        onNode(hasSetTextAction() and hasText("Seed")).performTextReplacement("8")
    }
    return listOf(
        draft("setup"),
        draft("too few factions left") {
            press("Banned factions")
            CATALOG.factions.map { it.name }.filter { hasNode(it) }.forEach { press(it) }
            onNodeWithText("Ban fewer: six factions are needed.").assertExists()
        },
        draft("a slice to pick") { press("Start draft") },
        draft("a faction to pick") {
            press("Start draft")
            press("Faction")
        },
        draft("a position to pick") {
            press("Start draft")
            pickFirst(5)
            press("Position")
        },
        draft("its setup again") {
            press("Start draft")
            press("Change setup")
        },
        draft("its setup changed") { changeSeed() },
        draft("in place of another") {
            changeSeed()
            press("Start draft")
        },
        draft("complete") { finishDraft() },
        draft("complete, with a tile") {
            finishDraft()
            onNodeWithContentDescription("Centre: tile 112", substring = true).pressed()
        },
    )
}

private fun join(): List<Sight> {
    fun join(name: String, sharing: SharingState = SharingState.Alone(), then: ComposeContentTestRule.() -> Unit = {}) =
        Sight(name, outside(Screen.Join), sharing = sharing, then = then)

    val filled: ComposeContentTestRule.() -> Unit = {
        type("Address", "192.168.1.20:47800")
        type("Code", "K7QM-2XRP")
    }
    return listOf(
        join("nothing typed"),
        join("filled in", then = filled),
        join("joining", SharingState.Joining),
        join("joining beside a followed game", SharingState.Following(connected = true, joining = true)),
        join("a problem", SharingState.Alone("The host does not answer."), filled),
    )
}

/** Where somebody else plays on this device than whose turn it is. */
private fun claimed(): List<Sight> {
    fun claimed(name: String, claims: Claims, lookedUp: Boolean = false, play: () -> Script = { game() }) = Sight(
        name,
        inGame(Screen.Now, play),
        lookedUp = lookedUp,
        sharing = SharingState.Following(connected = true),
        claims = claims,
    )

    val ben = Claims(mine = setOf(BEN))
    return listOf(
        claimed("who plays here", Claims(asked = false)),
        claimed("the turn of another device", ben, lookedUp = true),
        claimed("a secondary to answer", ben, lookedUp = true) {
            cards {
                pick(1, 2, 3, 4, 5, 6)
                startActionPhase()
                play(1)
            }
        },
    )
}

private fun devices(): List<Sight> {
    fun devices(name: String, sharing: SharingState, lookedUp: Boolean = false) =
        Sight(name, inGame(Screen.Devices), sharing = sharing, lookedUp = lookedUp)

    return listOf(
        devices("alone", SharingState.Alone()),
        devices("a problem", SharingState.Alone("This device is on no network.")),
        devices("hosting", HOSTING, lookedUp = true),
        devices("hosting on no network", HOSTING.copy(addresses = emptyList(), guests = 0), lookedUp = true),
        devices("following", SharingState.Following(connected = true), lookedUp = true),
        devices("hosting, deserted", HOSTING.copy(guests = 0, deserted = true), lookedUp = true),
        Sight(
            "following, with players of its own",
            inGame(Screen.Devices),
            sharing = SharingState.Following(connected = true),
            claims = Claims(mine = setOf(BEN), elsewhere = setOf(ANNA)),
            lookedUp = true,
        ),
        devices("following, cut off", SharingState.Following(connected = false, long = true), lookedUp = true),
    )
}

// In a game and outside one.

private fun reference(app: (Picker) -> AppState) = listOf(
    Sight("the search", app),
    Sight("an entry", app) {
        onNode(hasSetTextAction()).performTextInput("leadership")
        press("Leadership")
    },
    Sight("nothing found", app) { onNode(hasSetTextAction()).performTextInput("no such thing") },
)

private fun combat(app: (Picker) -> AppState) = listOf(
    Sight("no units", app),
    Sight("units", app) {
        pressDescribed("More: Attacker Fighter")
        pressDescribed("More: Defender Fighter")
    },
    Sight("the odds", app) {
        pressDescribed("More: Attacker Fighter")
        pressDescribed("More: Defender Fighter")
        press("Odds")
        awaitOdds()
    },
    Sight("a faction to choose", app) { pressDescribed("Attacker faction") },
    Sight("on the ground", app) { press("Ground") },
    Sight("damaged ships and cargo", app) {
        pressDescribed("More: Attacker Dreadnought")
        pressDescribed("More: Defender Fighter")
        press("Damaged ships and cargo")
        pressDescribed("Attacker Dreadnought I damaged plus 1")
        press("Attacker's cargo is known")
        press("Attacker's space dock is here")
    },
)

/** From the odds to the battle: what is not saved cannot be started on. */
private fun fight(odds: (Picker) -> AppState): List<Sight> {
    val ships = listOf("Attacker Fighter", "Attacker Dreadnought", "Defender Cruiser", "Defender Cruiser")

    fun at(
        name: String,
        vararg more: String,
        options: ComposeContentTestRule.() -> Unit = {},
        then: ComposeContentTestRule.() -> Unit = {},
    ) = Sight(name, odds) {
        (ships + more).forEach {
            pressDescribed("More: $it")
        }
        options()
        press("Start the battle")
        then()
    }

    fun ComposeContentTestRule.mentak() {
        pressDescribed("Defender faction")
        press("Mentak Coalition")
    }

    /** Whoever does, by name where the game knows them. */
    fun ComposeContentTestRule.roll(dice: String) =
        onNode(hasText("rolls $dice", substring = true) and hasClickAction()).pressed()

    fun ComposeContentTestRule.assaultCannon() =
        onNode(hasText("Assault Cannon") and hasAnyAncestor(hasTestTag("Attacker modifiers"))).pressed()

    fun ComposeContentTestRule.over() {
        press("Fast")
        fightToTheEnd()
    }
    return listOf(
        at("ready to roll"),
        at("one side has rolled") { roll("2 dice") },
        at("both have rolled") {
            roll("2 dice")
            // The button comes once the dice lie still.
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithText("Defender rolls 2 dice").fetchSemanticsNodes().isNotEmpty()
            }
            roll("2 dice")
        },
        at("ships chosen to be lost") {
            press("Fast")
            press("Fight round 1")
            if (onAllNodesWithText("Suggest").fetchSemanticsNodes().isNotEmpty()) press("Suggest")
        },
        at("a card to play before the roll") { press("Play a card") },
        at("a card to play on dice") {
            roll("2 dice")
            press("Play a card")
        },
        at("dice to roll again") {
            roll("2 dice")
            press("Play a card")
            listOf("Fighter", "Dreadnought").forEach {
                onNodeWithContentDescription("Attacker $it die 1", substring = true).pressed()
            }
        },
        at("a card played") {
            press("Play a card")
            pressDescribed("On the attacker's rolls: +1")
        },
        at("one die to change") {
            roll("2 dice")
            press("Play a card")
            onNodeWithContentDescription("Attacker Fighter die 1", substring = true).pressed()
        },
        at("ships to change by a card") {
            press("Play a card")
            pressDescribed("Attacker Dreadnought I")
        },
        at("a retreat that was stopped") {
            press("Play a card")
            press("Attacker has to retreat after round 1")
            press("Play a card")
            press("The attacker cannot retreat")
            onNode(hasText("Attacker") and isSelectable()).pressed()
        },
        at("the cards played") {
            press("Play a card")
            pressDescribed("On the attacker's rolls: +1")
            if (onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) pressDescribed("More")
            press("Cards played")
        },
        at("a card to name") {
            press("Play a card")
            pressDescribed("On the attacker's rolls: +1")
            if (onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) pressDescribed("More")
            press("Cards played")
            press("+1 on the attacker's rolls in round 1")
        },
        at("a barrage to roll", "Attacker Destroyer"),
        at("a barrage rolled", "Attacker Destroyer") { roll("2 barrage dice") },
        at("a barrage rolled, fast", "Attacker Destroyer") {
            press("Fast")
            press("Roll the barrage")
        },
        at("a retreat announced") {
            onNode(hasText("Defender") and isSelectable()).pressed()
        },
        at("a battle that was left") {
            roll("2 dice")
            pressDescribed("Back")
            pressDescribed("More: Defender Fighter")
        },
        at("a card to play on a barrage", "Attacker Destroyer") {
            roll("2 barrage dice")
            press("Play a card")
        },
        at("space cannon to fire", "Attacker PDS", "Defender PDS"),
        at("space cannon fired", "Attacker PDS", "Defender PDS") { roll("1 cannon die") },
        at("space cannon that hold fire", "Attacker PDS", "Defender PDS") { press("Hold fire") },
        at("space cannon, fast", "Attacker PDS", "Defender PDS") {
            press("Fast")
            roll("1 cannon die")
        },
        at("a card to play on space cannon", "Attacker PDS", "Defender PDS") {
            roll("1 cannon die")
            press("Play a card")
        },
        at("an ambush to make", options = { mentak() }),
        at("an ambush made", options = { mentak() }) { roll("2 ambush dice") },
        at("an ambush left out", options = { mentak() }) { press("No ambush") },
        at("an ambush, fast", options = { mentak() }) {
            press("Fast")
            roll("2 ambush dice")
        },
        at("a card to play on an ambush", options = { mentak() }) {
            roll("2 ambush dice")
            press("Play a card")
        },
        at(
            "a ship to lose to Assault Cannon",
            "Attacker Dreadnought",
            "Attacker Dreadnought",
            "Defender Carrier",
            options = { assaultCannon() },
        ) { pressDescribed("Defender Carrier I") },
        at("dice of a card") {
            press("Play a card")
            press("Roll 1 die for the attacker")
        },
        at("between two rounds") {
            press("Fast")
            press("Fight round 1")
            val take = hasText("Take ", substring = true) and hasClickAction()
            while (onAllNodes(take).fetchSemanticsNodes().isNotEmpty()) {
                if (onAllNodesWithText("Suggest").fetchSemanticsNodes().isNotEmpty()) press("Suggest")
                onNode(take).pressed()
            }
            press("Play a card")
        },
        at("no combat", "Defender PDS") {
            press("Play a card")
            listOf("Defender Cruiser I #1", "Defender Cruiser I #2").forEach { pressDescribed(it) }
            press("Destroy")
            press("Hold fire")
        },
        at("fast") { press("Fast") },
        at("fast, a round fought") {
            press("Fast")
            press("Fight round 1")
        },
        at("over") { over() },
        at("the acts of the bar") {
            over()
            if (onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) pressDescribed("More")
        },
    )
}

// A battle that is fought on several devices.

private val hitByAnna = AnnaOnBen.rolledUntil { it.waitsForHits(Side.Defender) }
private val annaBegins = AnnaOnBen.rolledUntil { true }

private fun shared(
    name: String,
    course: Course,
    screen: Screen.InGame,
    claims: Claims = Claims(mine = setOf(BEN)),
    lookedUp: Boolean = false,
    change: AppState.() -> Unit = {},
) = Sight(
    name,
    { Device().startShared(course, screen).apply(change) },
    lookedUp = lookedUp,
    sharing = SharingState.Following(connected = true),
    claims = claims,
)

private fun besideABattle() = listOf(
    shared("a battle that waits for this device", hitByAnna, Screen.Now, lookedUp = true),
    shared("a battle of others", annaBegins, Screen.Now, Claims(mine = setOf(CLEO)), lookedUp = true),
)

private fun odds(app: (Picker) -> AppState) = listOf(
    Sight("no units", app),
    Sight("units", app) {
        pressDescribed("More: Attacker Fighter")
        pressDescribed("More: Defender Fighter")
        awaitOdds()
    },
)

private fun sharedOdds() = listOf(
    shared("a battle of others to look at", annaBegins, Screen.Combat),
    shared("a battle out of reach", annaBegins, Screen.Combat) { cutOff() },
    shared("a battle of another version", annaBegins, Screen.Combat) { newerBattle() },
    shared("a battle that stays here", annaBegins, Screen.Combat) { olderHost() },
)

private fun sharedFight() = listOf(
    shared("own hits to place", hitByAnna, Screen.Fight),
    shared("hits of another device to place", hitByAnna, Screen.Fight, Claims(mine = setOf(ANNA)), lookedUp = true),
    shared("a roll of another device", annaBegins, Screen.Fight, lookedUp = true),
    shared("out of reach", hitByAnna, Screen.Fight, lookedUp = true) { cutOff() },
    shared("under an older host", hitByAnna, Screen.Fight) { olderHost() },
)

// Now, phase by phase.

private fun now(name: String, then: ComposeContentTestRule.() -> Unit = {}, play: () -> Script) =
    Sight(name, inGame(Screen.Now, play), then = then)

private fun cards(play: Script.() -> Unit = {}) = game(startIn = Phase.Strategy, play = play)

private fun strategy() = listOf(
    now("strategy, picks to come") { cards { pick(1, 2) } },
    now("strategy, all picked") { cards { pick(1, 2, 3, 4, 5, 6) } },
    now("strategy, the 0 token", then = { press("0 token: nobody") }) { cards { pick(1, 2, 3, 4, 5, 6) } },
)

private fun turns() = listOf(
    now("a turn") { midRound(6) },
    now("a turn with two cards") { midRound(4) },
    now("a turn, its card played") {
        midRound(6).apply {
            play(3)
            everyonesDone()
        }
    },
    now("a turn, advice against a pass", then = { press("Pass") }) { midRound(6) },
    now("the look-ups of a turn", then = {
        if (onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty()) pressDescribed("More")
    }) { midRound(6) },
    now("a turn, the menu of a player", then = { openRowMenu() }) { midRound(6) },
    now("everyone passed") {
        game { state.setup.seats.forEach { seat -> act { setPassed(seat.id, true) } } }
    },
)

private fun secondaries(): List<Sight> {
    fun played(card: Int) = cards {
        // Whoever holds the lowest card has the first turn.
        pick(card, 4, 5, 6, 7, 8)
        startActionPhase()
        play(card)
    }
    return listOf(
        now("secondaries, a speaker owed") { played(3) },
        now("secondaries") { played(1).apply { follow(BEN) } },
        now("secondaries, objectives to score") {
            cards {
                pick(8, 7, 6, 5, 4, 3)
                startActionPhase()
                repeat(5) { endTurn() }
                play(8)
            }
        },
    )
}

/** Two objectives lie open, and the first [steps] of the status phase are done. */
private fun inStatus(steps: Int, play: Script.() -> Unit = {}) = game {
    state.unrevealed().take(2).forEach { reveal(it.id) }
    play()
    everyonePasses()
    StatusStep.entries.take(steps).forEach { step -> act { finishStep(step) } }
}

private fun status() = listOf(
    now("status, scoring") { inStatus(steps = 0) },
    now("status, a secret to score", then = { pressDescribed("Anna: secret objective") }) { inStatus(steps = 0) },
    now("status, revealing") { inStatus(steps = 1) },
    now("status, a card to reveal", then = { press("Reveal objective") }) { inStatus(steps = 1) },
    now("status, the deck spent") {
        inStatus(steps = 1) { state.unrevealed().take(8).forEach { reveal(it.id) } }
    },
    now("status, every objective open") {
        inStatus(steps = 1) { state.unrevealed().forEach { reveal(it.id) } }
    },
) + (2..StatusStep.entries.size).map { now("status, $it steps done") { inStatus(steps = it) } }

private fun inAgenda(play: Script.() -> Unit = {}) = game(seats = 3) {
    agendaPhase()
    play()
}

/** One agenda after the other, each without a card, decided for. */
private fun decided(count: Int) = inAgenda {
    repeat(count) {
        openAgenda("Agenda ${it + 1}")
        resolve(Choice.For)
    }
}

private fun agenda() = listOf(
    now("agenda, none found") { inAgenda() },
    now("agenda, one found", then = { type("Card or name", "Minister of War") }) { inAgenda() },
    now("agenda, not listed", then = { press("Agenda not listed") }) { inAgenda() },
    now("agenda, the second") { decided(1) },
    now("agenda, a second vote") {
        inAgenda {
            openCard("regulations")
            resolve(Choice.For)
            openCard("miscount")
            resolve(Choice.Named("Fleet Regulations"))
        }
    },
    now("agendas done") { decided(2) },
    now("agendas done, another", then = { press("Another agenda") }) { decided(2) },
)

private fun ComposeContentTestRule.fillIn() {
    onNode(hasText("For") and isSelectable()).pressed()
    press("7")
}

private fun ballots() = listOf(
    now("ballot, nothing chosen") { inAgenda { openAgenda() } },
    now("ballot, filled in", then = { fillIn() }) { inAgenda { openAgenda() } },
    now("ballot for a player") {
        inAgenda {
            openCard("minister_war")
            vote(Choice.Player(ANNA), 4)
        }
    },
    now("ballot for a planet") { inAgenda { openAgenda("", AgendaType.Law, AgendaOutcome.ElectPlanet) } },
    now("ballot, a rider", then = { press("Rider or prediction") }) { inAgenda { openAgenda() } },
    now("ballot, a rider filled in", then = {
        press("Rider or prediction")
        inSheet("Cleo")
        inSheet("Against")
    }) { inAgenda { openAgenda() } },
    now("ballot, a vote to change", then = {
        pressDescribed("More: Ben")
        press("Change vote")
    }) {
        inAgenda {
            openAgenda()
            vote(Choice.For, 4)
        }
    },
    now("ballot, a vote that is not asked for", then = { press("Ben votes anyway") }) { withoutBensVote() },
    now("ballot, advice against a vote", then = {
        press("Ben votes anyway")
        inSheet("For")
        inSheet("4")
        inSheet("Cast")
    }) { withoutBensVote() },
)

private fun withoutBensVote() = withNekro(3) {
    agendaPhase()
    openAgenda()
}

private fun results(): List<Sight> {
    fun voted(vararg votes: Int) = inAgenda {
        openAgenda()
        votes.forEachIndexed { index, count -> vote(if (index == 0) Choice.For else Choice.Against, count) }
        repeat(3 - votes.size) { abstain() }
    }
    return listOf(
        now("result, clear") { voted(9, 4) },
        now("result, another outcome", then = { press("Another outcome") }) { voted(9, 4) },
        now("result, a tie") { voted(4, 4) },
        now("result, no votes") { voted() },
        now("result, a planet's controller", then = { press("Record Lodor") }) {
            inAgenda {
                openCard("holy_planet_of_ixth")
                vote(Choice.Named("Lodor"), 2)
                repeat(2) { abstain() }
            }
        },
    )
}

private fun won() = game {
    points(BEN, 10)
    endGame(BEN)
}

/** What can come over Now, or in its place, in any phase. */
private fun overNow() = listOf(
    now("a winner") { won() },
    now("the end asked for") { game { points(BEN, 10) } },
    Sight("back after a long while", {
        val device = Device()
        device.start(game()).also { device.clock.time += AWAY_AFTER }
    }),
    Sight("only to be looked at", readOnly(Screen.Now)),
)

// The other screens of a game.

private fun score(): List<Sight> {
    fun score(name: String, then: ComposeContentTestRule.() -> Unit = {}, play: () -> Script = ::scored) =
        Sight(name, inGame(Screen.Score, play), then = then)

    fun ledger(then: ComposeContentTestRule.() -> Unit = {}): ComposeContentTestRule.() -> Unit = {
        pressDescribed("1. Ben 2")
        then()
    }
    return listOf(
        score("nothing scored") { game() },
        score("standings"),
        score("objectives to remove", then = { press("Edit") }),
        score("a card to reveal", then = { press("Reveal an objective") }),
        score("a secret to score", then = { pressDescribed("Anna: secret objective") }),
        score("a ledger", then = ledger()),
        score("the menu of a ledger", then = ledger { openRowMenu() }),
        score("a secret to score from a ledger", then = ledger { press("Score a secret") }),
        score("the end asked for") { game { points(BEN, 10) } },
        score("playing on", then = { press("Keep playing") }) { game { points(BEN, 10) } },
        score("the deck spent") { inStatus(steps = 1) { state.unrevealed().take(8).forEach { reveal(it.id) } } },
        score("the evening over", then = { press("End the game now") }),
        score("a winner", play = ::won),
        Sight("only to be looked at", readOnly(Screen.Score)),
    )
}

/** Ben has an objective and a point from the ledger's own list. */
private fun scored() = game {
    val first = state.unrevealed().first().id
    reveal(first)
    score(BEN, first)
    addPoints(BEN, "sftt")
}

private fun players(): List<Sight> {
    fun sheet(name: String, then: ComposeContentTestRule.() -> Unit = {}) = Sight(
        name,
        inGame(Screen.Players) {
            game(ruleset = BASE_GAME.copy(pok = true)) {
                tech(BEN, "gd")
                act { gainPlanet(BEN, CATALOG.planets.first().id) }
            }
        },
    ) {
        press("Ben")
        then()
    }
    return listOf(
        Sight("the list", inGame(Screen.Players)),
        sheet("a sheet"),
        sheet("the menu of a row") { openRowMenu() },
        sheet("a technology to add") { pressDescribed("Add technology to Ben") },
        sheet("a planet to add") { pressDescribed("Add planet to Ben") },
        sheet("a relic to add") { pressDescribed("Add relic to Ben") },
    )
}

private fun tools() = listOf(
    Sight("without the expedition", inGame(Screen.Tools)),
    Sight("with the expedition", inGame(Screen.Tools) { game(ruleset = EDGE_GAME) }),
)

private fun seats(): List<Sight> {
    val seats = inGame(Screen.Seats)
    return listOf(
        Sight("the list", seats),
        Sight("an open seat", seats) { openSeat(1, "Anna") },
        Sight("a faction to choose", seats) {
            openSeat(1, "Anna")
            pressDescribed("Faction of player 1: none")
        },
        Sight("a checklist", seats) {
            openSeat(1, "Anna")
            pressDescribed("Faction of player 1: none")
            press("The Federation of Sol")
            pressDescribed("Setup checklist of player 1")
        },
        Sight("events to choose", seats) {
            press("Thunder's Edge")
            press("Galactic events: none")
        },
    )
}

private fun table(): List<Sight> {
    val moments = mapOf(
        "a turn" to { midRound(6) },
        "a turn with two cards" to { midRound(4) },
        "paused" to { midRound(6).apply { act { pauseClock() } } },
        "strategy" to { cards { pick(1, 2) } },
        "secondaries" to { midRound(6).apply { play(3) } },
        "status" to { inStatus(steps = 0) },
        "the steps at the table" to { inStatus(steps = 2) },
        "a ballot" to { inAgenda { openAgenda() } },
        "a winner" to ::won,
        "the end asked for" to { game { points(BEN, 10) } },
    )
    return listOf("standing" to TableLook(), "flat" to TableLook(flat = true)).flatMap { (lies, look) ->
        moments.map { (name, play) ->
            Sight("$lies, $name", { Device().start(play(), Screen.Table).apply { chooseTable(look) } })
        }
    } + Sight("only to be looked at", readOnly(Screen.Table))
}

/** On the clock: a turn, the answers to a strategy card, and a pause. */
private fun timed(screen: Screen.InGame) = listOf(TableLook(), TableLook(flat = true)).take(
    if (screen ==
        Screen.Table
    ) {
        2
    } else {
        1
    },
)
    .flatMap { look ->
        fun sight(name: String, play: Script, then: AppState.() -> Unit = {}) = Sight("on the clock, $name, $look", {
            Device().start(play, screen, TimerRules.Default).apply {
                chooseTable(look)
                then()
            }
        })
        listOf(
            sight("a turn", midRound(6)),
            sight(
                "answers",
                midRound(8).apply {
                    endTurn()
                    play(4)
                },
            ),
            sight("a pause", midRound(6)) { session.perform { pauseClock() } },
        )
    }

private fun laws(): List<Sight> {
    val some = inGame(Screen.Laws) {
        inAgenda {
            openCard("minister_war")
            resolve(Choice.Player(BEN))
        }
    }
    val gone = inGame(Screen.Laws) {
        inAgenda {
            openCard("regulations")
            resolve(Choice.Against)
        }
    }
    return listOf(
        Sight("none", inGame(Screen.Laws)),
        Sight("one in play", some),
        Sight("the menu of a law", some) { openRowMenu() },
        Sight("one voted down", gone),
        Sight("its vote put right", gone) { tap("Fleet Regulations") },
    )
}

private fun expedition(): List<Sight> {
    fun at(name: String, then: ComposeContentTestRule.() -> Unit = {}, play: Script.() -> Unit = {}) =
        Sight(name, inGame(Screen.Frontier) { game(ruleset = EDGE_GAME, play = play) }, then = then)
    return listOf(
        at("nothing claimed"),
        at("a slice to claim", then = { press("Influence") }),
        at("a roll due") { claim(ANNA, "resources") },
        at("a real die", then = { press("Real die") }) { claim(ANNA, "resources") },
        at("a roll to read", then = { press("Roll") }) { claim(ANNA, "resources") },
        at("the Fracture open") {
            claim(ANNA, "resources")
            rollFracture(10)
        },
        Sight("without the box", inGame(Screen.Frontier)),
    )
}

private fun timer(): List<Sight> = listOf(
    Sight("off", inGame(Screen.Timer)),
    Sight("on", inGame(Screen.Timer) { timed() }),
    Sight("following a strategy card", inGame(Screen.Timer) { following() }),
    Sight("only to be looked at", {
        val device = Device()
        device.start(timed(), Screen.Timer)
        device.damageOpenGame()
        device.start()
    }),
    Sight(
        "a game that is over",
        inGame(Screen.Timer) {
            timed {
                points(BEN, 10)
                endGame(BEN)
            }
        },
    ),
)

private fun timeline(): List<Sight> {
    fun timeline(name: String, play: () -> Script = { midRound(6) }, then: ComposeContentTestRule.() -> Unit = {}) =
        Sight(name, inGame(Screen.Timeline, play), then = then)

    fun ComposeContentTestRule.openAct() = onAllNodesWithTag(ACT)[2].pressed()

    fun form(name: String, play: () -> Script = { midRound(6) }, then: ComposeContentTestRule.() -> Unit = {}) =
        timeline("correct, $name", play) {
            press("Correct")
            press(name)
            then()
        }
    return listOf(
        timeline("acts"),
        timeline("an open act") { openAct() },
        timeline("a rewind asked for") {
            openAct()
            onNode(hasContentDescription("Rewind to here: ", substring = true)).pressed()
        },
        timeline("correct") { press("Correct") },
        form("Points"),
        form("Speaker"),
        form("Turn and passing"),
        form("Turn and passing", { game { everyonePasses() } }).let { it.copy(name = "${it.name} after the last") },
        form("Strategy cards"),
        form("Strategy cards") { pressDescribed("Card Trade") }.let { it.copy(name = "${it.name}, one chosen") },
        form("Counters"),
        timeline("summary so far") { press("Summary") },
        timeline("summary of a finished game", { summaryGame() }),
        Sight("only to be looked at", readOnly(Screen.Timeline)),
    )
}
