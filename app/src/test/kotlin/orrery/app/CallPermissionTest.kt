package orrery.app

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import orrery.game.SeatId

@RunWith(RobolectricTestRunner::class)
class CallPermissionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the question comes when it is asked for, and only once`() {
        lateinit var ask: () -> Unit
        compose.setContent { ask = rememberCallPermission() }
        val activity = compose.runOnIdle { shadowOf(compose.activity) }
        compose.runOnIdle { assertNull(activity.lastRequestedPermission) }

        compose.runOnIdle { ask() }
        compose.runOnIdle {
            val asked = activity.lastRequestedPermission.requestedPermissions.toList()
            assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked)
        }
        val first = activity.lastRequestedPermission
        compose.runOnIdle { ask() }
        compose.runOnIdle { assertEquals(first, activity.lastRequestedPermission) }
    }

    @Test
    fun `claiming a seat asks, and claiming none does not`() {
        val claimed = mutableListOf<Set<SeatId>>()
        lateinit var claim: (Set<SeatId>) -> Unit
        compose.setContent { claim = askingToCall { claimed += it } }
        val activity = compose.runOnIdle { shadowOf(compose.activity) }

        compose.runOnIdle { claim(emptySet()) }
        compose.runOnIdle { assertNull(activity.lastRequestedPermission) }
        compose.runOnIdle { claim(setOf(SeatId(1))) }
        compose.runOnIdle { assertNotNull(activity.lastRequestedPermission) }
        assertEquals(listOf(emptySet(), setOf(SeatId(1))), claimed)
    }
}
