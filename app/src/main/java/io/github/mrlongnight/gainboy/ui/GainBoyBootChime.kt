package io.github.mrlongnight.gainboy.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Synthesizes and streams the boot cues; only explicit device mute or zero media volume suppresses them. */
object GainBoyBootChime {
    internal const val SAMPLE_RATE = 22_050
    internal const val GAME_INTRO_DURATION_MS = 7_300
    private const val AMPLITUDE = 0.17
    private const val STREAM_CHUNK_SAMPLES = 2_048
    private const val ORIGINAL_BOOT_FIRST_TONE_HZ = 1_048.576
    private const val ORIGINAL_BOOT_SECOND_TONE_HZ = 2_080.5
    private const val ORIGINAL_BOOT_TONE_SWITCH_MS = 165L
    private const val ORIGINAL_BOOT_ENVELOPE_STEP_MS = 51.25
    private const val ORIGINAL_BOOT_DURATION_MS = 820L

    suspend fun playIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        playSamplesIfAllowed(context, createSamples())
    }

    suspend fun playGameIntroIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        playSamplesIfAllowed(context, createGameIntroSamples())
    }

    suspend fun playPixelTransitionIfAllowed(context: Context) = withContext(Dispatchers.IO) {
        playSamplesIfAllowed(context, createPixelTransitionSamples())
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
            withTimeout(samples.size * 1_000L / SAMPLE_RATE + 1_000L) {
                while (track.playbackHeadPosition.toLong() < samples.size.toLong()) {
                    delay(10L)
                }
            }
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
        val bassNotes = arrayOf(
            doubleArrayOf(55.0, 55.0, 65.41, 82.41, 55.0, 73.42, 82.41, 73.42),
            doubleArrayOf(43.65, 43.65, 65.41, 87.31, 43.65, 65.41, 87.31, 82.41),
            doubleArrayOf(65.41, 65.41, 82.41, 98.0, 65.41, 82.41, 98.0, 110.0),
            doubleArrayOf(49.0, 49.0, 73.42, 98.0, 49.0, 73.42, 98.0, 87.31)
        )
        val arpNotes = arrayOf(
            doubleArrayOf(220.0, 261.63, 329.63, 392.0, 329.63, 261.63, 293.66, 329.63),
            doubleArrayOf(174.61, 220.0, 261.63, 349.23, 261.63, 220.0, 246.94, 261.63),
            doubleArrayOf(261.63, 329.63, 392.0, 493.88, 392.0, 329.63, 349.23, 392.0),
            doubleArrayOf(196.0, 246.94, 293.66, 392.0, 293.66, 246.94, 261.63, 293.66)
        )
        val chords = arrayOf(
            doubleArrayOf(110.0, 130.81, 164.81),
            doubleArrayOf(87.31, 110.0, 130.81),
            doubleArrayOf(130.81, 164.81, 196.0),
            doubleArrayOf(98.0, 123.47, 146.83)
        )
        var bassPhase = 0.0
        var noiseState = 0x13579BDF
        var previousNoise = 0.0

        for (index in samples.indices) {
            val seconds = index.toDouble() / SAMPLE_RATE
            val beatIndex = (seconds / 0.5).toInt()
            val beatPosition = seconds - beatIndex * 0.5
            val eighthIndex = (seconds / 0.25).toInt()
            val eighthPosition = seconds - eighthIndex * 0.25
            val barIndex = (seconds / 2.0).toInt().coerceAtMost(3)
            val barPosition = seconds - barIndex * 2.0
            val noteIndex = eighthIndex % 8

            val kick = if (beatPosition < 0.30) {
                val phase = 2.0 * PI * (
                    48.0 * beatPosition +
                        72.0 * (1.0 - exp(-beatPosition * 23.0)) / 23.0
                    )
                val body = sin(phase) * exp(-beatPosition * 10.5)
                val attack = sin(2.0 * PI * 165.0 * beatPosition) *
                    exp(-beatPosition * 72.0) * 0.075
                (body * 0.62 + attack) * 0.72
            } else {
                0.0
            }

            val bassFrequency = bassNotes[barIndex][noteIndex]
            bassPhase += 2.0 * PI * bassFrequency / SAMPLE_RATE
            val bassAttack = (eighthPosition / 0.012).coerceIn(0.0, 1.0)
            val bassRelease = ((0.25 - eighthPosition) / 0.035).coerceIn(0.0, 1.0)
            val bassShape = 0.62 + 0.38 * exp(-eighthPosition * 4.5)
            val bassEnvelope = bassAttack * bassRelease * bassShape
            val bassWave = sin(bassPhase) + sin(2.0 * bassPhase) * 0.22 +
                sin(3.0 * bassPhase) * 0.045
            val bass = bassWave * bassEnvelope * 0.23

            val padAttack = (barPosition / 0.20).coerceIn(0.0, 1.0)
            val padRelease = ((2.0 - barPosition) / 0.28).coerceIn(0.0, 1.0)
            val padEnvelope = minOf(padAttack, padRelease)
            var pad = 0.0
            for (frequency in chords[barIndex]) {
                val phase = 2.0 * PI * frequency * seconds
                pad += sin(phase) + sin(phase * 2.0) * 0.10
            }
            pad *= padEnvelope * 0.020

            val arpFrequency = arpNotes[barIndex][noteIndex]
            val arpPhase = 2.0 * PI * arpFrequency * seconds
            val arpAttack = (1.0 - exp(-eighthPosition * 180.0))
            val arpEnvelope = arpAttack * exp(-eighthPosition * 8.5)
            val arp = (sin(arpPhase) + sin(arpPhase * 2.0) * 0.18 +
                sin(arpPhase * 3.0) * 0.045) * arpEnvelope * 0.058

            noiseState = noiseState * 1_664_525 + 1_013_904_223
            val noise = ((noiseState ushr 16) and 0x7fff) / 16_384.0 - 1.0
            val filteredNoise = noise - previousNoise * 0.92
            previousNoise = noise

            val offbeat = eighthIndex % 2 == 1
            val hatDecay = if (offbeat) 23.0 else 78.0
            val hatLevel = if (offbeat) 0.034 else 0.013
            val hat = filteredNoise * exp(-eighthPosition * hatDecay) * hatLevel
            val clapBeat = beatIndex % 4 == 1 || beatIndex % 4 == 3
            val clap = if (clapBeat && beatPosition < 0.17) {
                filteredNoise * exp(-beatPosition * 27.0) * 0.072
            } else {
                0.0
            }

            val sidechain = 0.78 + 0.22 * (1.0 - exp(-beatPosition * 8.0))
            val fadeIn = (seconds / 0.08).coerceIn(0.0, 1.0)
            val fadeOut = ((frameCount.toDouble() / SAMPLE_RATE - seconds) / 0.18)
                .coerceIn(0.0, 1.0)
            val mixed = (kick + bass + (pad + arp) * sidechain + hat + clap) *
                minOf(fadeIn, fadeOut)
            val limited = kotlin.math.tanh(mixed * 1.35) * 0.72
            samples[index] = (limited * Short.MAX_VALUE).toInt().toShort()
        }
        return samples
    }
    internal fun createPixelTransitionSamples(): ShortArray {
        val durationMs = 1_200
        val samples = ShortArray(SAMPLE_RATE * durationMs / 1_000)
        var noiseState = 0x2468ACE1
        val notes = doubleArrayOf(880.0, 659.25, 523.25, 783.99, 392.0, 261.63)
        for (index in samples.indices) {
            val seconds = index.toDouble() / SAMPLE_RATE
            val progress = index.toDouble() / (samples.size - 1)
            val step = (seconds / 0.075).toInt()
            val stepPosition = seconds - step * 0.075
            val note = notes[step % notes.size]
            val envelope = exp(-stepPosition * 28.0)
            val phase = 2.0 * PI * note * seconds
            val digitalTone = (sin(phase) + sin(phase * 2.0) * 0.22) * envelope * 0.22
            noiseState = noiseState * 1_664_525 + 1_013_904_223
            val noise = ((noiseState ushr 16) and 0x7fff) / 16_384.0 - 1.0
            val pixelClick = if (stepPosition < 0.009) {
                noise * exp(-stepPosition * 500.0) * 0.075
            } else {
                0.0
            }
            val fadeIn = (seconds / 0.025).coerceIn(0.0, 1.0)
            val fadeOut = ((1.0 - progress) / 0.035).coerceIn(0.0, 1.0)
            val value = kotlin.math.tanh((digitalTone + pixelClick) * fadeIn * fadeOut * 1.4) * 0.68
            samples[index] = (value * Short.MAX_VALUE).toInt().toShort()
        }
        samples[samples.lastIndex] = 0
        return samples
    }

}