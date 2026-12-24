package orrery.app.ui.share

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import orrery.app.NearbyHost
import orrery.app.PHONE
import orrery.app.SharingState
import orrery.app.ui.design.OrreryTheme

/** A game that turns up while a finger is on its way to a field moves no field from under it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class JoinFieldsTest {
    @get:Rule
    val compose = createComposeRule()

    private var hosts by mutableStateOf(emptyList<NearbyHost>())

    private fun host(address: String) = NearbyHost(address, listOf(address), "t")

    private fun places() = listOf("Address", "Code").map {
        compose.onNodeWithContentDescription(it).getUnclippedBoundsInRoot()
    }

    @Test
    fun `the fields stay where they are when games are found`() {
        compose.setContent { OrreryTheme { JoinScreen(SharingState.Alone(), { _, _ -> }, {}, hosts) } }
        val before = places()

        hosts = listOf(host("192.168.1.20:47800"))
        compose.onNodeWithText("A game on this network").assertIsDisplayed()
        assertEquals(before, places())

        hosts += host("192.168.1.21:47800")
        compose.onNodeWithText("Game 2 on this network").assertIsDisplayed()
        assertEquals(before, places())
    }
}
