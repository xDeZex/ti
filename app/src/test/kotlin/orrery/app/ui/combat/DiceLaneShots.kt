package orrery.app.ui.combat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.PHONE
import orrery.app.StillTheme
import orrery.app.shoot
import orrery.catalog.UnitType
import orrery.combat.RolledDie
import orrery.combat.Salvo

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class DiceLaneShots {
    @get:Rule
    val compose = createComposeRule()

    private val few = salvo(
        RolledDie(ship(UnitType.Dreadnought), face = 5, needs = 5),
        RolledDie(ship(UnitType.Dreadnought), face = 10, needs = 5),
        RolledDie(ship(UnitType.Cruiser), face = 8, needs = 7, rerolled = 2),
        RolledDie(ship(UnitType.Cruiser), face = 3, needs = 7, rerolled = 1),
        RolledDie(ship(UnitType.Fighter), face = 6, needs = 9),
    )

    private val many = salvo(
        *dice(UnitType.WarSun, 3, 3, 9, 1),
        *dice(UnitType.Dreadnought, 5, 10, 4, 6),
        *dice(UnitType.Cruiser, 7, 2, 7, 10, 5),
        *dice(UnitType.Carrier, 9, 8, 9),
        *dice(UnitType.Fighter, 9, 10, 1, 4, 9, 6, 7, 3, 10, 2, 8, 5, 9),
    )

    private fun dice(type: UnitType, needs: Int, vararg faces: Int) =
        faces.map { RolledDie(ship(type), it, needs) }.toTypedArray()

    private var salvo by mutableStateOf<Salvo?>(null)

    /** The lane of [dice] on the ground of a group, [rolled] for so many milliseconds; null is before the roll. */
    private fun shoot(name: String, dice: Salvo, rolled: Long?, day: Boolean = false, shaken: Boolean = false) {
        compose.setContent {
            StillTheme(day) {
                Column(Modifier.testTag("lane").background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        DiceLane(
                            dice.unrolled(),
                            salvo,
                            rememberTumble(salvo, animated = true),
                            shaken,
                            Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        if (rolled != null) {
            compose.showing { salvo = dice }
            compose.mainClock.advanceTimeBy(rolled)
        } else if (shaken) {
            compose.mainClock.advanceTimeBy(330)
        }
        compose.shoot(name, compose.onNodeWithTag("lane"))
    }

    @Test
    fun waiting() = shoot("dice-lane-waiting", few, rolled = null)

    @Test
    fun shaken() = shoot("dice-lane-shaken", few, rolled = null, shaken = true)

    @Test
    fun rolling() = shoot("dice-lane-rolling", few, rolled = 500)

    @Test
    fun landing() = shoot("dice-lane-landing", few, rolled = 1600)

    @Test
    fun settled() = shoot("dice-lane-settled", few, rolled = 5000)

    @Test
    fun settledByDay() = shoot("dice-lane-settled-day", few, rolled = 5000, day = true)

    @Test
    fun oneMiss() = shoot("dice-lane-one", salvo(few.dice.last()), rolled = 5000)

    @Test
    fun manyRolling() = shoot("dice-lane-many-rolling", many, rolled = 2500)

    @Test
    fun manySettled() = shoot("dice-lane-many-settled", many, rolled = 5000)

    @Test
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    fun largeText() = shoot("dice-lane-large-text", many, rolled = 5000)
}
