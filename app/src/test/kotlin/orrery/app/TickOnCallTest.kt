package orrery.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TickOnCallTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `each new call is felt once, and not one from before`() {
        val calls = MutableStateFlow<Call?>(Call("old", "Ben: your turn"))
        var ticks = 0
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks++
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) { TickOnCall(calls) }
        }

        fun ticksAfter(call: Call?): Int {
            compose.runOnIdle { calls.value = call }
            return compose.runOnIdle { ticks }
        }
        assertEquals(0, ticksAfter(Call("old", "Benno: your turn")))
        assertEquals(0, ticksAfter(null))
        assertEquals(1, ticksAfter(Call("new", "Ben, Cleo: the secondary of Trade")))
        assertEquals(1, ticksAfter(Call("new", "Cleo: the secondary of Trade")))
        assertEquals(2, ticksAfter(Call("newer", "Ben: your turn")))
    }
}
