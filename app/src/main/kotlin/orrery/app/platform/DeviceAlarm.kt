package orrery.app.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.logging.Level
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import orrery.app.logger
import orrery.game.clock.TimerSignal
import orrery.store.TimerSignals

/** How the turn timer makes itself heard and felt. */
fun interface TimerAlarm {
    fun call(signal: TimerSignal, how: TimerSignals)
}

private const val RATE = 22_050

/** Rise and fall of a tone, without which it clicks. */
private const val EDGE = RATE / 100

/** Kept well longer than it sounds: a wireless speaker lags behind. */
private const val TAIL = 2_000L

/**
 * One signal: [tones] of so many hertz for so many milliseconds, 0 Hz for the pauses between them. Tones and pauses take
 * turns, and the vibration has the same rhythm.
 */
internal class Call(val loudness: Double, vararg val tones: Pair<Int, Int>)

internal fun TimerSignal.asCall(): Call = when (this) {
    // One soft tone.
    TimerSignal.Nearly -> Call(0.25, 880 to 100)

    // Two tones falling.
    TimerSignal.Over -> Call(0.4, 880 to 130, 0 to 60, 587 to 220)

    // Three short ones alike.
    TimerSignal.BankLow -> Call(0.5, 1047 to 80, 0 to 80, 1047 to 80, 0 to 80, 1047 to 80)

    // High and low twice over, at full strength.
    TimerSignal.BankEmpty -> Call(0.9, 1319 to 180, 0 to 50, 988 to 180, 0 to 50, 1319 to 180, 0 to 50, 988 to 400)
}

/** The call as 16 bit mono at [RATE]. */
private fun Call.samples(): ShortArray {
    val parts = tones.map { (hz, millis) ->
        val length = RATE * millis / 1_000
        ShortArray(length) {
            val edge = min(1.0, min(it, length - 1 - it).toDouble() / EDGE)
            (sin(2 * PI * hz * it / RATE) * edge * loudness * Short.MAX_VALUE).toInt().toShort()
        }
    }
    val all = ShortArray(parts.sumOf { it.size })
    parts.fold(0) { at, part ->
        part.copyInto(all, at)
        at + part.size
    }
    return all
}

/** On the media stream, so that the volume keys set how loud it is. A device that cannot is silent. */
class DeviceAlarm(context: Context) : TimerAlarm {
    private val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    private val later = Handler(Looper.getMainLooper())

    override fun call(signal: TimerSignal, how: TimerSignals) {
        val call = signal.asCall()
        if (how.vibration) vibrate(call)
        if (how.sound) sound(call)
    }

    private fun vibrate(call: Call) {
        val motor = vibrator?.takeIf { it.hasVibrator() } ?: return
        // Off and on in turn, beginning with no wait.
        val timings = longArrayOf(0) + call.tones.map { it.second.toLong() }
        val effect = VibrationEffect.createWaveform(timings, -1)
        // The usage has to be said: Android takes a short vibration without one for touch feedback, and mutes it with that.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motor.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            vibrateAsNotification(motor, effect)
        }
    }

    /** Before Android 13 the usage is an audio one, and of those a media usage says nothing about a vibration. */
    @Suppress("DEPRECATION") // Its successor came with Android 13.
    private fun vibrateAsNotification(motor: Vibrator, effect: VibrationEffect) {
        val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        motor.vibrate(effect, usage)
    }

    private fun sound(call: Call) {
        try {
            val samples = call.samples()
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
                .build()
            try {
                track.write(samples, 0, samples.size)
                track.play()
                later.postDelayed(track::release, samples.size * 1_000L / RATE + TAIL)
            } catch (e: RuntimeException) {
                track.release()
                throw e
            }
        } catch (e: RuntimeException) { // No sound is never worth a crash in a game.
            logger.log(Level.WARNING, "The timer's signal cannot be played", e)
        }
    }
}
