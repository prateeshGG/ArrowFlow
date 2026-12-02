package com.arrowflow.feature.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.sin

public interface GameFeedback {
    public fun playSlide(
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
    )

    public fun playBump(
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
    )

    public fun playWin(
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
    )
}

/**
 * Lightweight zero-asset PCM tone synthesizer and haptic feedback controller.
 */
@Singleton
public class AndroidGameFeedback
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : GameFeedback {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        override fun playSlide(
            soundEnabled: Boolean,
            hapticsEnabled: Boolean,
        ) {
            if (hapticsEnabled) vibrate(durationMs = 18L, amplitude = 80)
            if (soundEnabled) playToneAsync(freqHz = 620.0, durationMs = 70)
        }

        override fun playBump(
            soundEnabled: Boolean,
            hapticsEnabled: Boolean,
        ) {
            if (hapticsEnabled) vibrate(durationMs = 45L, amplitude = 180)
            if (soundEnabled) playToneAsync(freqHz = 210.0, durationMs = 110)
        }

        override fun playWin(
            soundEnabled: Boolean,
            hapticsEnabled: Boolean,
        ) {
            if (hapticsEnabled) vibrate(durationMs = 35L, amplitude = 140)
            if (soundEnabled) playToneAsync(freqHz = 880.0, durationMs = 160)
        }

        @Suppress("TooGenericExceptionCaught")
        private fun vibrate(
            durationMs: Long,
            amplitude: Int,
        ) {
            try {
                val vibrator =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    } ?: return
                if (!vibrator.hasVibrator()) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            } catch (_: Throwable) {
                // Ignored on headless/test environments without vibrator service.
            }
        }

        @Suppress("TooGenericExceptionCaught")
        private fun playToneAsync(
            freqHz: Double,
            durationMs: Int,
        ) {
            scope.launch {
                try {
                    val samples = synthesizeToneSamples(freqHz = freqHz, durationMs = durationMs)
                    val minBuf =
                        AudioTrack
                            .getMinBufferSize(
                                TONE_SAMPLE_RATE_HZ,
                                AudioFormat.CHANNEL_OUT_MONO,
                                AudioFormat.ENCODING_PCM_16BIT,
                            ).coerceAtLeast(0)
                    val bufferSize = maxOf(samples.size * BYTES_PER_PCM16_SAMPLE, minBuf)
                    val track =
                        AudioTrack
                            .Builder()
                            .setAudioAttributes(
                                AudioAttributes
                                    .Builder()
                                    .setUsage(AudioAttributes.USAGE_GAME)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build(),
                            ).setAudioFormat(
                                AudioFormat
                                    .Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(TONE_SAMPLE_RATE_HZ)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build(),
                            ).setBufferSizeInBytes(bufferSize)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build()
                    try {
                        track.write(samples, 0, samples.size)
                        track.play()
                        kotlinx.coroutines.delay(durationMs.toLong() + AUDIO_RELEASE_PAD_MS)
                        runCatching { track.stop() }
                    } finally {
                        track.release()
                    }
                } catch (_: Throwable) {
                    // Ignored when audio hardware is unavailable (e.g. Robolectric).
                }
            }
        }

        private fun synthesizeToneSamples(
            freqHz: Double,
            durationMs: Int,
        ): ShortArray {
            val numSamples = (TONE_SAMPLE_RATE_HZ * durationMs) / MILLIS_PER_SECOND
            return ShortArray(numSamples) { idx ->
                val env = 1.0 - (idx.toDouble() / numSamples)
                val angle = 2.0 * PI * idx * freqHz / TONE_SAMPLE_RATE_HZ
                (sin(angle) * env * TONE_AMPLITUDE).toInt().toShort()
            }
        }
    }

private const val TONE_SAMPLE_RATE_HZ = 22_050
private const val MILLIS_PER_SECOND = 1_000
private const val TONE_AMPLITUDE = 12_000.0
private const val BYTES_PER_PCM16_SAMPLE = 2
private const val AUDIO_RELEASE_PAD_MS = 40L
