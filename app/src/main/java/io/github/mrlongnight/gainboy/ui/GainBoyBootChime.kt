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

/** Small synthesized startup cue. It yields to mute state and any active music playback. */
object GainBoyBootChime {
    private const val SAMPLE_RATE = 22_050
    private const val FIRST_TONE_HZ = 660.0
    private const val SECOND_TONE_HZ = 990.0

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
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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
            if (track.write(samples, 0, samples.size) > 0) {
                track.play()
                delay(360L)
            }
        } finally {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.release()
        }
    }

    internal fun createSamples(): ShortArray {
        val firstToneSamples = SAMPLE_RATE / 9
        val totalSamples = firstToneSamples + SAMPLE_RATE / 5
        return ShortArray(totalSamples) { index ->
            val isFirstTone = index < firstToneSamples
            val frequency = if (isFirstTone) FIRST_TONE_HZ else SECOND_TONE_HZ
            val toneIndex = if (isFirstTone) index else index - firstToneSamples
            val toneLength = if (isFirstTone) firstToneSamples else totalSamples - firstToneSamples
            val attack = (toneIndex / (SAMPLE_RATE * 0.006)).coerceIn(0.0, 1.0)
            val release = ((toneLength - toneIndex) / (SAMPLE_RATE * 0.025)).coerceIn(0.0, 1.0)
            val envelope = minOf(attack, release)
            val sample = sin(2.0 * PI * frequency * toneIndex / SAMPLE_RATE) * envelope * 0.20
            (sample * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
