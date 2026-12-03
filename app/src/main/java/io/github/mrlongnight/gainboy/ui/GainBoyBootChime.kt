package io.github.mrlongnight.gainboy.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/** Original synthesized 8-bit startup fanfare; yields to mute state and active music playback. */
object GainBoyBootChime {
    internal const val SAMPLE_RATE = 22_050
    private const val NOTE_DURATION_MS = 105
    private const val NOTE_GAP_MS = 14
    private const val AMPLITUDE = 0.17

    private val STARTUP_MELODY_HZ = intArrayOf(
        523, 659, 784, 1_047,
        784, 659, 880, 784,
        659, 587, 784, 1_047
    )

    suspend fun playIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@withContext
        if (
            audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT ||
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ||
            audioManager.isMusicActive
        ) {
            return@withContext
        }

        val samples = createSamples()
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return@withContext

        try {
            if (track.write(samples, 0, samples.size) == samples.size) {
                track.play()
                delay(samples.size * 1_000L / SAMPLE_RATE + 60L)
            }
        } finally {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.release()
        }
    }

    internal fun melodyFrequenciesForTest(): IntArray = STARTUP_MELODY_HZ.copyOf()

    internal fun createSamples(): ShortArray {
        val noteSamples = SAMPLE_RATE * NOTE_DURATION_MS / 1_000
        val gapSamples = SAMPLE_RATE * NOTE_GAP_MS / 1_000
        val samplesPerNote = noteSamples + gapSamples
        return ShortArray(samplesPerNote * STARTUP_MELODY_HZ.size) { index ->
            val noteIndex = index / samplesPerNote
            val notePosition = index % samplesPerNote
            if (notePosition >= noteSamples) {
                0
            } else {
                val frequency = STARTUP_MELODY_HZ[noteIndex]
                val attack = (notePosition / (SAMPLE_RATE * 0.004)).coerceIn(0.0, 1.0)
                val release = ((noteSamples - notePosition) / (SAMPLE_RATE * 0.018))
                    .coerceIn(0.0, 1.0)
                val envelope = minOf(attack, release)
                val phase = (notePosition * frequency.toDouble() / SAMPLE_RATE) % 1.0
                val pulseWave = if (phase < 0.25) 1.0 else -1.0 / 3.0
                val softEdge = sin(2.0 * PI * phase) * 0.08
                val sample = (pulseWave + softEdge) * envelope * AMPLITUDE
                (sample * Short.MAX_VALUE).toInt().toShort()
            }
        }
    }
}
