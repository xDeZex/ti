package orrery.app

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.elementNames
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.rules.about
import orrery.app.rules.agenda
import orrery.app.rules.archive
import orrery.app.rules.ballots
import orrery.app.rules.besideABattle
import orrery.app.rules.claimed
import orrery.app.rules.combat
import orrery.app.rules.devices
import orrery.app.rules.drafts
import orrery.app.rules.expedition
import orrery.app.rules.fight
import orrery.app.rules.home
import orrery.app.rules.join
import orrery.app.rules.laws
import orrery.app.rules.maps
import orrery.app.rules.odds
import orrery.app.rules.overNow
import orrery.app.rules.players
import orrery.app.rules.reference
import orrery.app.rules.results
import orrery.app.rules.score
import orrery.app.rules.seats
import orrery.app.rules.secondaries
import orrery.app.rules.setup
import orrery.app.rules.sharedFight
import orrery.app.rules.sharedOdds
import orrery.app.rules.status
import orrery.app.rules.strategy
import orrery.app.rules.table
import orrery.app.rules.timed
import orrery.app.rules.timeline
import orrery.app.rules.timer
import orrery.app.rules.tools
import orrery.app.rules.turns
import orrery.app.ui.archive.save
import orrery.app.update.UpdateState
import orrery.testkit.Script
import orrery.testkit.game

/**
 * What a screen shows at one time. [app] is how it got there, where the system's file picker is the one given, and
 * [then] what is done on it.
 *
 * @param rests false where docs/UX.md lets brass stand elsewhere than in the dock
 * @param lookedUp nothing is to be done here, so there is no brass
 */
internal data class Sight(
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

internal fun outside(screen: Screen): (Picker) -> AppState = { Device().start().apply { navigator.open(screen) } }

internal fun inGame(screen: Screen.InGame, play: () -> Script = { game() }): (Picker) -> AppState =
    { Device().start(play(), screen) }

/** Home with these games saved, the last one played last. */
internal fun homeWith(vararg games: Script): AppState = Device().start().apply { games.forEach(::save) }

/** A game with a line this app cannot read, so that it can only be looked at. */
internal fun readOnly(screen: Screen.InGame): (Picker) -> AppState = {
    val device = Device()
    device.start(game(), screen)
    device.damageOpenGame()
    device.start()
}
