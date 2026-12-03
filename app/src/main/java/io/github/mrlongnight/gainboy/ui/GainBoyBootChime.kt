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
import kotlin.math.exp
import kotlin.math.sin

/** Synthesizes and streams the boot cues; only explicit device mute or zero media volume suppresses them. */
object GainBoyBootChime {
    internal const val SAMPLE_RATE = 22_050
    internal const val GAME_INTRO_DURATION_MS = 6_500
    private const val AMPLITUDE = 0.17
    private const val STREAM_CHUNK_SAMPLES = 2_048
    private const val ORIGINAL_BOOT_FIRST_TONE_HZ = 1_048.576
    private const val ORIGINAL_BOOT_SECOND_TONE_HZ = 2_080.5
    private const val ORIGINAL_BOOT_TONE_SWITCH_MS = 150L
    private const val ORIGINAL_BOOT_ENVELOPE_STEP_MS = 46.875
    private const val ORIGINAL_BOOT_DURATION_MS = 750L

    suspend fun playIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        playSamplesIfAllowed(context, createSamples())
    }

    suspend fun playGameIntroIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        playSamplesIfAllowed(context, createGameIntroSamples())
    }

    private suspend fun playSamplesIfAllowed(context: Context, samples: ShortArray) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return
        if (
            audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT ||
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        ) {
            return
        }

        val minimumBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minimumBuffer <= 0) return
        val bufferSize = maxOf(minimumBuffer, 4_096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        try {
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            track.setVolume(1f)
            track.play()
            var offset = 0
            while (offset < samples.size) {
                val count = minOf(STREAM_CHUNK_SAMPLES, samples.size - offset)
                val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) return
                offset += written
            }
            val bufferedMs = bufferSize * 1_000L / (SAMPLE_RATE * Short.SIZE_BYTES)
            delay(bufferedMs + 100L)
        } finally {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.release()
        }
    }

    internal fun originalBootFrequenciesForTest(): DoubleArray = doubleArrayOf(
        ORIGINAL_BOOT_FIRST_TONE_HZ,
        ORIGINAL_BOOT_SECOND_TONE_HZ
    )

    /**
     * Recreates the original DMG boot ROM's two-tone chime:
     * 50% square wave, a short 1048.576 Hz tone, then 2080.5 Hz with
     * the Game Boy's stepped volume-envelope fade.
     */
    internal fun createSamples(): ShortArray {
        val frameCount = (SAMPLE_RATE * ORIGINAL_BOOT_DURATION_MS + 500L) / 1_000L
        val switchFrame = SAMPLE_RATE * ORIGINAL_BOOT_TONE_SWITCH_MS / 1_000L
        val envelopeStepFrames = SAMPLE_RATE * ORIGINAL_BOOT_ENVELOPE_STEP_MS / 1_000.0

        return ShortArray(frameCount.toInt()) { index ->
            val frequency = if (index < switchFrame) {
                ORIGINAL_BOOT_FIRST_TONE_HZ
            } else {
                ORIGINAL_BOOT_SECOND_TONE_HZ
            }
            val seconds = index.toDouble() / SAMPLE_RATE
            val phase = (seconds * frequency) % 1.0
            val squareWave = if (phase < 0.5) 1.0 else -1.0
            val envelopeSteps = (index / envelopeStepFrames).toInt()
            val volume = (15 - envelopeSteps).coerceIn(0, 15) / 15.0
            val sample = squareWave * volume * AMPLITUDE
            (sample * Short.MAX_VALUE).toInt().toShort()
        }
    }

    internal fun createGameIntroSamples(): ShortArray {
        val frameCount = SAMPLE_RATE * GAME_INTRO_DURATION_MS / 1_000
        val samples = ShortArray(frameCount)
        val bassNotes = doubleArrayOf(55.0, 55.0, 65.4, 55.0, 73.4, 55.0, 65.4, 82.4)
        val beatFrames = SAMPLE_RATE / 2
        val eighthFrames = SAMPLE_RATE / 4
        var noiseState = 0x13579BDF

        for (index in samples.indices) {
            val seconds = index.toDouble() / SAMPLE_RATE
            val beatPosition = index % beatFrames
            val kickSeconds = beatPosition.toDouble() / SAMPLE_RATE
            val kick = if (kickSeconds < 0.24) {
                val frequency = 48.0 + 92.0 * exp(-kickSeconds * 24.0)
                sin(2.0 * PI * frequency * kickSeconds) * exp(-kickSeconds * 18.0) * 0.48
            } else {
                0.0
            }

            val stepIndex = index / eighthFrames
            val stepSeconds = (index % eighthFrames).toDouble() / SAMPLE_RATE
            val bassFrequency = bassNotes[stepIndex % bassNotes.size]
            val bassEnvelope = exp(-stepSeconds * 8.0)
            val bass = (
                sin(2.0 * PI * bassFrequency * stepSeconds) +
                    sin(4.0 * PI * bassFrequency * stepSeconds) * 0.18
                ) * bassEnvelope * 0.22

            noiseState = noiseState * 1_664_525 + 1_013_904_223
            val noise = ((noiseState ushr 16) and 0x7fff) / 16_384.0 - 1.0
            val hat = if (stepSeconds < 0.045) {
                noise * exp(-stepSeconds * 72.0) * 0.065
            } else {
                0.0
            }

            val chordSeconds = stepSeconds
            val chord = if (stepIndex % 8 == 0 && chordSeconds < 0.72) {
                val chordEnvelope = exp(-chordSeconds * 3.8)
                (
                    sin(2.0 * PI * 110.0 * chordSeconds) +
                        sin(2.0 * PI * 138.6 * chordSeconds) +
                        sin(2.0 * PI * 164.8 * chordSeconds)
                    ) * chordEnvelope * 0.045
            } else {
                0.0
            }

            val fadeIn = (seconds / 0.04).coerceIn(0.0, 1.0)
            val fadeOut = ((frameCount.toDouble() / SAMPLE_RATE - seconds) / 0.14)
                .coerceIn(0.0, 1.0)
            val mixed = ((kick + bass + hat + chord) * minOf(fadeIn, fadeOut))
                .coerceIn(-0.95, 0.95)
            samples[index] = (mixed * Short.MAX_VALUE).toInt().toShort()
        }
        return samples
    }
}