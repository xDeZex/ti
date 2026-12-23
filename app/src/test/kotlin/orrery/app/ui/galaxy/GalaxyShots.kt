package orrery.app.ui.galaxy

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.Device
import orrery.app.PHONE
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.shoot

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalaxyShots {
    @get:Rule
    val compose = createComposeRule()

    private val app = Device().start()

    @Test
    @Config(qualifiers = PHONE)
    fun phone() = shoot("galaxy-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("galaxy-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun phoneDetails() = shootDetails("galaxy-details-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletDetails() = shootDetails("galaxy-details-tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun phonePullList() = shootPullList("galaxy-pull-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletPullList() = shootPullList("galaxy-pull-tablet")

    /** Seats 1 and 4 with their faction's home system placed, the others open. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneHomes() = shoot("galaxy-homes-phone", MAP_STRING.homes("05", "01"))

    @Test
    @Config(qualifiers = TABLET)
    fun tabletHomes() = shoot("galaxy-homes-tablet", MAP_STRING.homes("05", "01"))

    @Test
    @Config(qualifiers = PHONE)
    fun phoneDraft() = shootDraft("draft-setup-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletDraft() = shootDraft("draft-setup-tablet")

    /** Further down the same page: the pool, the open bans and the first slices. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneDraftSlices() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.onNodeWithText("Banned factions").performScrollTo().performClick()
        compose.onNodeWithText("The Winnu").performScrollTo().performClick()
        compose.onNodeWithText("Slice 1").performScrollTo()
        compose.shoot("draft-setup-slices-phone")
    }

    /** The setup over a started draft with a changed seed: both ways on are in the dock. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneChangeSetup() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.onNodeWithText("Start draft").performClick()
        compose.pickFirst(5)
        compose.onNodeWithText("Change setup").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Seed")).performScrollTo().performTextReplacement("8")
        compose.shoot("draft-change-setup-phone")
    }

    /** Rows somebody has already taken, with who did. */
    @Test
    @Config(qualifiers = PHONE)
    fun phoneTaken() {
        startWithPicks()
        compose.onNodeWithText("Position").performClick()
        compose.shoot("draft-taken-phone")
    }

    private fun shootDraft(name: String) {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneMidDraft() = shootMidDraft("draft-picks-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletMidDraft() = shootMidDraft("draft-picks-tablet")

    private fun shootMidDraft(name: String) {
        startWithPicks()
        compose.shoot(name)
    }

    private fun startWithPicks() {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.onNodeWithText("Start draft").performClick()
        compose.choose("Position", "Position 1 · Speaker")
        compose.choose("Position", "Position 3")
        compose.choose("Slice", "Slice 2")
        compose.choose("Position", "Position 4")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun phoneResult() = shootResult("draft-result-phone")

    @Test
    @Config(qualifiers = TABLET)
    fun tabletResult() = shootResult("draft-result-tablet")

    private fun shootResult(name: String) {
        compose.setContent { Shell(app) }
        compose.openDraft()
        compose.finishDraft()
        compose.shoot(name)
    }

    private fun String.homes(first: String, fourth: String): String = split(",").toMutableList()
        .also {
            it[19] = first
            it[28] = fourth
        }
        .joinToString(",")

    private fun shootPullList(name: String) {
        compose.setContent { Shell(app) }
        compose.openGalaxy(MAP_STRING)
        compose.onNodeWithText("Pull list").performClick()
        compose.shoot(name)
    }

    private fun shoot(name: String, mapString: String = MAP_STRING) {
        compose.setContent { Shell(app) }
        compose.openGalaxy(mapString)
        compose.shoot(name)
    }

    /** A tile with a legendary planet, a space station and an anomaly. */
    private fun shootDetails(name: String) {
        compose.setContent { Shell(app) }
        compose.openGalaxy(MAP_STRING.replace("18,46,", "18,92,"))
        compose.onNodeWithContentDescription("tile 92", substring = true).performScrollTo().performClick()
        compose.shoot(name)
    }
}
