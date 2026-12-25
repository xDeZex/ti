package orrery.app.ui.combat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import orrery.app.StillTheme
import orrery.catalog.FactionId
import orrery.catalog.UnitType
import orrery.combat.Battlefield
import orrery.combat.Course
import orrery.combat.Fight
import orrery.combat.Matchup
import orrery.combat.Party
import orrery.combat.fight
import orrery.game.log.GameState
import orrery.testkit.CATALOG

/** What [pick] makes of the battle of the first seed for which it makes something. */
internal fun <T : Any> Matchup.firstOf(pick: (Fight) -> T?): T =
    (0L..5_000L).firstNotNullOf { seed -> fight(CATALOG, seed)?.let(pick) }

/** The battle of the first seed that is as [wanted]. */
internal fun Matchup.fightWhere(wanted: (Fight) -> Boolean): Fight = firstOf { it.takeIf(wanted) }

/** The screen of a battle as the tests host it; "Start over" takes [seed]. */
@Composable
internal fun HostedFight(
    course: Course,
    onCourse: (Course) -> Unit,
    seed: Long = 99,
    onDone: () -> Unit = {},
    game: GameState? = null,
) = StillTheme {
    FightScreen(CATALOG, course, onCourse, seed = { seed }, onDone = onDone, onBack = {}, game = game)
}

/** A test of the battle screen: the test and the screen share the [course]. */
abstract class FightScreenHost(private val field: Battlefield = Battlefield.Space) {
    @get:Rule
    val compose = createComposeRule()

    protected var course by mutableStateOf<Course?>(null)

    /** How many times the battle was put away. */
    protected var done = 0
        private set

    protected val now get() = compose.runOnIdle { checkNotNull(course).now }

    protected fun party(vararg units: Pair<UnitType, Int>, faction: String? = null, bonus: Int = 0) =
        Party(counts = mapOf(*units), faction = faction?.let(::FactionId), bonus = bonus)

    protected fun show(
        attacker: Party,
        defender: Party,
        fast: Boolean = false,
        wanted: (Fight) -> Boolean = { true },
    ) = show(Course(Matchup(field, attacker, defender).fightWhere(wanted)).inFast(fast))

    protected fun show(first: Course) {
        course = first
        compose.setContent { Screen() }
    }

    @Composable
    protected open fun Screen() = HostedFight(checkNotNull(course), { course = it }, onDone = { done++ })

    protected fun shown(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    protected fun gone(text: String) = compose.onAllNodesWithText(text, substring = true).assertCountEquals(0)
}
