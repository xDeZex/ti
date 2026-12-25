package orrery.app.rules

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import orrery.app.AnnaOnBen
import orrery.app.AppState
import orrery.app.Claims
import orrery.app.Device
import orrery.app.Picker
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Sight
import orrery.app.cutOff
import orrery.app.fightToTheEnd
import orrery.app.newerBattle
import orrery.app.olderHost
import orrery.app.rolledUntil
import orrery.app.startShared
import orrery.app.ui.combat.awaitOdds
import orrery.app.waitsForHits
import orrery.combat.Course
import orrery.combat.Side
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.CLEO

// A battle: its units and odds, the fight, and one fought on several devices.

internal fun combat(app: (Picker) -> AppState) = listOf(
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
internal fun fight(odds: (Picker) -> AppState): List<Sight> {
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

internal fun besideABattle() = listOf(
    shared("a battle that waits for this device", hitByAnna, Screen.Now, lookedUp = true),
    shared("a battle of others", annaBegins, Screen.Now, Claims(mine = setOf(CLEO)), lookedUp = true),
)

internal fun odds(app: (Picker) -> AppState) = listOf(
    Sight("no units", app),
    Sight("units", app) {
        pressDescribed("More: Attacker Fighter")
        pressDescribed("More: Defender Fighter")
        awaitOdds()
    },
)

internal fun sharedOdds() = listOf(
    shared("a battle of others to look at", annaBegins, Screen.Combat),
    shared("a battle out of reach", annaBegins, Screen.Combat) { cutOff() },
    shared("a battle of another version", annaBegins, Screen.Combat) { newerBattle() },
    shared("a battle that stays here", annaBegins, Screen.Combat) { olderHost() },
)

internal fun sharedFight() = listOf(
    shared("own hits to place", hitByAnna, Screen.Fight),
    shared("hits of another device to place", hitByAnna, Screen.Fight, Claims(mine = setOf(ANNA)), lookedUp = true),
    shared("a roll of another device", annaBegins, Screen.Fight, lookedUp = true),
    shared("out of reach", hitByAnna, Screen.Fight, lookedUp = true) { cutOff() },
    shared("under an older host", hitByAnna, Screen.Fight) { olderHost() },
)
