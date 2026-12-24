package io.github.mrlongnight.gainboy.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.data.MediaStoreAudioFingerprintReader
import io.github.mrlongnight.gainboy.dsp.CustomDspAudioProcessor
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.ui.state.AutomaticTrimState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private val scope = MainScope()
    private val currentUri = MutableStateFlow<Uri?>(null)
    private var preferences: DspPreferencesRepository? = null

    override fun onCreate() {
        super.onCreate()

        val processor = CustomDspAudioProcessor()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, DspRenderersFactory(this, processor))
            .setAudioAttributes(attributes, true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { exoPlayer ->
                val disabledOffload = TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(
                        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                    )
                    .build()
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setAudioOffloadPreferences(disabledOffload)
                    .build()
                exoPlayer.setHandleAudioBecomingNoisy(true)
                exoPlayer.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val uri = mediaItem?.localConfiguration?.uri
                        if (uri != currentUri.value) {
                            // Never carry the previous set's gain into the next one.
                            DspEngineBridge.setTrackTrimDb(0f)
                            currentUri.value = uri
                        }
                    }
                })
            }

        startTrackTrimUpdates()
        session = MediaSession.Builder(this, player!!).build()
    }

    /** Runs in the service so the trim stays correct when no UI exists. */
    private fun startTrackTrimUpdates() {
        val repository = DspPreferencesRepository(applicationContext)
        preferences = repository
        val cache by lazy { AudioAnalysisCacheRepository(applicationContext) }
        scope.launch {
            combine(currentUri, repository.dspSettings) { uri, settings -> uri to settings }
                .collectLatest { (uri, settings) ->
                    DspEngineBridge.setSettings(settings)
                    if (uri == null) return@collectLatest
                    // Re-check, because the analysis may finish while this set is already playing.
                    while (true) {
                        try {
                            DspEngineBridge.setTrackTrimDb(trimFor(cache, uri, settings))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            DspEngineBridge.setTrackTrimDb(0f)
                        }
                        delay(TRIM_REFRESH_MS)
                    }
                }
        }
    }

    private suspend fun trimFor(
        cache: AudioAnalysisCacheRepository,
        uri: Uri,
        settings: DspSettings
    ): Float {
        val fingerprint = MediaStoreAudioFingerprintReader.read(applicationContext, uri) ?: return 0f
        val entry = cache.loudnessEntry(uri) ?: return 0f
        if (entry.sourceFingerprint != fingerprint.cacheKey() || !entry.analyzable) return 0f
        val result = cache.resultFrom(entry) ?: return 0f
        if (!result.loudnessApplicable) return 0f
        return AutomaticTrimState().applyAnalysis(uri.toString(), result, settings).trimDb
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session

    /** Swiping the app away while nothing is playing must not leave an idle service behind. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        if (
            currentPlayer == null ||
            !currentPlayer.playWhenReady ||
            currentPlayer.mediaItemCount == 0
        ) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        preferences?.close()
        preferences = null
        DspEngineBridge.clearTrackTrim()
        session?.release()
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private class DspRenderersFactory(
        context: Context,
        private val processor: CustomDspAudioProcessor
    ) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParameters: Boolean
        ): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setAudioProcessors(arrayOf<AudioProcessor>(processor))
                .build()
    }

    private companion object {
        const val TRIM_REFRESH_MS = 5_000L
    }
}
