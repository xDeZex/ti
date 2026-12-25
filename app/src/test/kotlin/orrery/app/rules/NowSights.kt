package orrery.app.rules

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import orrery.app.Claims
import orrery.app.Device
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Sight
import orrery.app.inGame
import orrery.app.readOnly
import orrery.app.ui.agenda.withNekro
import orrery.app.ui.table.midRound
import orrery.catalog.AgendaOutcome
import orrery.catalog.AgendaType
import orrery.game.agenda.Choice
import orrery.game.clock.AWAY_AFTER
import orrery.game.log.setPassed
import orrery.game.round.Phase
import orrery.game.round.StatusStep
import orrery.game.round.finishStep
import orrery.game.score.unrevealed
import orrery.testkit.ANNA
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.abstain
import orrery.testkit.agendaPhase
import orrery.testkit.game
import orrery.testkit.openAgenda
import orrery.testkit.openCard
import orrery.testkit.resolve
import orrery.testkit.vote

// Now, phase by phase.

/** Where somebody else plays on this device than whose turn it is. */
internal fun claimed(): List<Sight> {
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

private fun now(name: String, then: ComposeContentTestRule.() -> Unit = {}, play: () -> Script) =
    Sight(name, inGame(Screen.Now, play), then = then)

internal fun cards(play: Script.() -> Unit = {}) = game(startIn = Phase.Strategy, play = play)

internal fun strategy() = listOf(
    now("strategy, picks to come") { cards { pick(1, 2) } },
    now("strategy, all picked") { cards { pick(1, 2, 3, 4, 5, 6) } },
    now("strategy, the 0 token", then = { press("0 token: nobody") }) { cards { pick(1, 2, 3, 4, 5, 6) } },
)

internal fun turns() = listOf(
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

internal fun secondaries(): List<Sight> {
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
internal fun inStatus(steps: Int, play: Script.() -> Unit = {}) = game {
    state.unrevealed().take(2).forEach { reveal(it.id) }
    play()
    everyonePasses()
    StatusStep.entries.take(steps).forEach { step -> act { finishStep(step) } }
}

internal fun status() = listOf(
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

internal fun inAgenda(play: Script.() -> Unit = {}) = game(seats = 3) {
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

internal fun agenda() = listOf(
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

internal fun ballots() = listOf(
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

internal fun results(): List<Sight> {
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

internal fun won() = game {
    points(BEN, 10)
    endGame(BEN)
}

/** What can come over Now, or in its place, in any phase. */
internal fun overNow() = listOf(
    now("a winner") { won() },
    now("the end asked for") { game { points(BEN, 10) } },
    Sight("back after a long while", {
        val device = Device()
        device.start(game()).also { device.clock.time += AWAY_AFTER }
    }),
    Sight("only to be looked at", readOnly(Screen.Now)),
)
