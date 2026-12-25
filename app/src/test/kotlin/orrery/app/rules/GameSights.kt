package orrery.app.rules

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import orrery.app.AppState
import orrery.app.Claims
import orrery.app.Device
import orrery.app.HOSTING
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Sight
import orrery.app.inGame
import orrery.app.openSeat
import orrery.app.readOnly
import orrery.app.tap
import orrery.app.ui.table.midRound
import orrery.app.ui.timeline.ACT
import orrery.app.ui.timeline.summaryGame
import orrery.app.ui.timer.following
import orrery.app.ui.timer.timed
import orrery.game.agenda.Choice
import orrery.game.clock.TimerRules
import orrery.game.clock.pauseClock
import orrery.game.score.unrevealed
import orrery.game.sheet.gainPlanet
import orrery.store.TableLook
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.CATALOG
import orrery.testkit.EDGE_GAME
import orrery.testkit.Script
import orrery.testkit.claim
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.rollFracture
import orrery.testkit.tech

// The other screens of a game.

internal fun devices(): List<Sight> {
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

internal fun score(): List<Sight> {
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

internal fun players(): List<Sight> {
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

internal fun tools() = listOf(
    Sight("without the expedition", inGame(Screen.Tools)),
    Sight("with the expedition", inGame(Screen.Tools) { game(ruleset = EDGE_GAME) }),
)

internal fun seats(): List<Sight> {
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

internal fun table(): List<Sight> {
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
internal fun timed(screen: Screen.InGame) = listOf(TableLook(), TableLook(flat = true)).take(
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

internal fun laws(): List<Sight> {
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

internal fun expedition(): List<Sight> {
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

internal fun timer(): List<Sight> = listOf(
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

internal fun timeline(): List<Sight> {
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
