package orrery.app.ui.score

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot
import orrery.catalog.GalacticEventId
import orrery.catalog.ObjectiveId
import orrery.catalog.TechId
import orrery.catalog.VpSourceId
import orrery.game.agenda.Choice
import orrery.game.log.setEliminated
import orrery.game.score.addPoints
import orrery.game.score.toggleScore
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.game.sheet.Counter
import orrery.game.sheet.adjustCounter
import orrery.game.sheet.gainTech
import orrery.testkit.ANNA
import orrery.testkit.BASE_GAME
import orrery.testkit.BEN
import orrery.testkit.Script
import orrery.testkit.game
import orrery.testkit.openCard
import orrery.testkit.resolve

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScoreShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("score-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("score-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `eight long names on phone`() {
        val seats = defaultSeats(8).map { it.copy(name = "Bartholomew the ${it.id.index + 1}th") }
        val app = Device().start(Script(createGame(seats, BASE_GAME)), Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot("score-crowded-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `seat ledger on phone`() = shootLedger("score-ledger-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `seat ledger on tablet`() = shootLedger("score-ledger-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `secret sheet on phone`() = shootSecretSheet("secret-sheet-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `secret sheet on tablet`() = shootSecretSheet("secret-sheet-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `end of game dialog on phone`() = shootEndGame("score-end-game-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun `end of game dialog on tablet`() = shootEndGame("score-end-game-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `a tie at the end on phone`() {
        val rules = BASE_GAME.copy(
            thundersEdge = true,
            galacticEvents = setOf(GalacticEventId("civilized_society")),
        )
        val play = game(seats = 3, ruleset = rules) {
            points(ANNA, 10)
            points(BEN, 10)
            act { adjustCounter(BEN, Counter.TradeGoods, 2) }
            everyonePasses()
            finishStatus()
        }
        shootEndGame("score-end-game-tie-phone", play)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a secret made public on phone`() {
        val play = game(seats = 3) {
            openCard("classified")
            resolve(Choice.Named("Form a Spy Network"))
            score(BEN, ObjectiveId("fsn"))
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithText("Reveal an objective").performScrollTo()
        compose.shoot("score-public-secret-phone")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `progress hints on phone`() {
        val play = game(seats = 6) {
            reveal(ObjectiveId("diversify"))
            reveal(ObjectiveId("monument"))
            act { gainTech(ANNA, TechId("gd")) }
            act { gainTech(ANNA, TechId("sr")) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot("score-hints-phone")
    }

    private fun shootLedger(name: String) {
        val play = game(seats = 6) {
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
            act { addPoints(BEN, VpSourceId("sftt")) }
            act { toggleScore(BEN, ObjectiveId("ans")) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("1. Ben 3").performClick()
        compose.shoot(name)
    }

    private fun shootSecretSheet(name: String) {
        val play = game(seats = 6) { act { toggleScore(ANNA, ObjectiveId("ans")) } }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.onNodeWithContentDescription("Anna: secret objective").performScrollTo().performClick()
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun shootEndGame(name: String, play: Script = game(seats = 6) { points(BEN, 10) }) {
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot(name, compose.onNode(isDialog()))
    }

    private fun shoot(name: String) {
        val play = game(seats = 6) {
            endTurn()
            pass()
            endTurn()
            points(ANNA, 3)
            points(BEN, 4)
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `an eliminated seat on phone`() {
        val play = game(seats = 6) {
            points(ANNA, 3)
            points(BEN, 4)
            reveal(ObjectiveId("corner"))
            score(BEN, ObjectiveId("corner"))
            act { setEliminated(BEN, true) }
        }
        val app = Device().start(play, Screen.Score)
        compose.setContent { Shell(app) }
        compose.shoot("score-eliminated-phone")
    }
}
