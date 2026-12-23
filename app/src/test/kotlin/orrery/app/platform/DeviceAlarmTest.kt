package orrery.app.platform

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import orrery.game.clock.TimerSignal
import orrery.store.TimerSignals

@RunWith(RobolectricTestRunner::class)
class DeviceAlarmTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val vibrator = shadowOf(context.getSystemService(VibratorManager::class.java).defaultVibrator)

    private fun call(how: TimerSignals) = TimerSignal.entries.forEach { DeviceAlarm(context).call(it, how) }

    @Test
    fun `the four calls differ, and the last is the strongest`() {
        val calls = TimerSignal.entries.map { it.asCall() }
        assertEquals(4, calls.map { it.tones.toList() }.distinct().size)
        assertEquals(calls.last().loudness, calls.maxOf { it.loudness })
        assertTrue(calls.dropLast(1).all { it.loudness < calls.last().loudness })
    }

    @Test
    fun `it vibrates only when the device is set to`() {
        vibrator.setHasVibrator(true)
        call(TimerSignals(vibration = false))
        assertFalse(vibrator.isVibrating)
        call(TimerSignals(sound = false))
        assertTrue(vibrator.isVibrating)
    }

    @Test
    fun `it says what the vibration is for, so that it is not taken for touch feedback`() {
        vibrator.setHasVibrator(true)
        call(TimerSignals(sound = false))
        val said = vibrator.vibrationAttributesFromLastVibration as VibrationAttributes
        assertEquals(VibrationAttributes.USAGE_MEDIA, said.usage)
    }

    @Test
    @Config(sdk = [31])
    fun `before Android 13 it says so as a notification`() {
        vibrator.setHasVibrator(true)
        call(TimerSignals(sound = false))
        // Android 12 itself turns the audio usage into this.
        val said = vibrator.vibrationAttributesFromLastVibration as VibrationAttributes
        assertEquals(VibrationAttributes.USAGE_NOTIFICATION, said.usage)
    }

    @Test
    fun `a device without a vibrator is fine`() {
        vibrator.setHasVibrator(false)
        call(TimerSignals())
        assertFalse(vibrator.isVibrating)
    }
}
