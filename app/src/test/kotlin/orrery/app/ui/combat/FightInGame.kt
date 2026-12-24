package orrery.app.ui.combat

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import orrery.app.Device
import orrery.app.Screen
import orrery.app.Shell
import orrery.app.tapAsShown
import orrery.app.tapDescribed
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.catalog.label
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.Side
import orrery.game.setup.createGame
import orrery.game.setup.defaultSeats
import orrery.testkit.BASE_GAME
import orrery.testkit.Script

/** What is left of a smaller phone on its side, 740 by 360 dp, inside its bars and camera. */
internal const val SMALL_PHONE_SIDEWAYS_INSET = "w692dp-h312dp-land-420dpi"

/** More ships than most tables ever put into one battle. */
internal val LargeFleets = Matchup(
    attacker = Party(
        counts = mapOf(
            UnitType.Flagship to 1,
            UnitType.WarSun to 2,
            UnitType.Dreadnought to 5,
            UnitType.Cruiser to 4,
            UnitType.Fighter to 9,
        ),
    ),
    defender = Party(
        counts = mapOf(
            UnitType.Dreadnought to 5,
            UnitType.Carrier to 4,
            UnitType.Cruiser to 6,
            UnitType.Destroyer to 5,
            UnitType.Fighter to 10,
        ),
    ),
)

/** Opens a battle in a game by way of its sides: Anna of L1Z1X attacks Bartholomew of Sol with the ships of [matchup]. */
internal fun ComposeContentTestRule.fightInGame(matchup: Matchup) {
    val seats = defaultSeats(6).mapIndexed { index, seat ->
        val name = listOf("Anna", "Bartholomew the Great", "Cleo", "Dan", "Eve", "Finn")[index]
        seat.copy(name = name, faction = listOf("l1z1x", "sol").getOrNull(index)?.let(::FactionId))
    }
    val app = Device().start(Script(createGame(seats, BASE_GAME)), Screen.Combat)
    setContent { Shell(app) }
    choose(Side.Attacker, "Anna")
    choose(Side.Defender, "Bartholomew the Great")
    for ((side, party) in Side.entries.associateWith(matchup::party)) {
        party.counts.forEach { (type, count) ->
            // Not by touch: a small phone on its side shows too little of the units.
            val more = onNodeWithContentDescription("More: ${side.label} ${type.label}")
            repeat(count) { more.performSemanticsAction(SemanticsActions.OnClick) }
        }
    }
    tapAsShown("Start the battle")
}

/** Says that [player] fights on [side], where the sides are entered. */
internal fun ComposeContentTestRule.choose(side: Side, player: String) {
    tapDescribed("${side.label} faction")
    tapDescribed("${side.label} is $player")
}

/** The odds come when they are ready. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeContentTestRule.awaitOdds() =
    waitUntilAtLeastOneExists(hasContentDescription("Attacker wins", substring = true), 10_000)
