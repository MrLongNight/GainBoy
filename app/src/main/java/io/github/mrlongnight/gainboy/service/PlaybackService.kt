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
import io.github.mrlongnight.gainboy.data.PipelineLog
import io.github.mrlongnight.gainboy.dsp.CustomDspAudioProcessor
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.ui.state.AutomaticTrimState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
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
                            DspEngineBridge.setTrackTrimDb(UNANALYZED_TRIM_DB)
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
            currentUri.collectLatest { uri ->
                // Looked up once per set: an analysis finishing mid-set must not make the volume jump.
                val result = uri?.let {
                    try {
                        cachedResult(cache, it)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
                repository.dspSettings.collect { settings ->
                    DspEngineBridge.setSettings(settings)
                    if (uri != null) {
                        val trimDb = if (result == null) {
                            UNANALYZED_TRIM_DB
                        } else {
                            // Loud first: always give the limiter its full budget.
                            val loud = settings.copy(allowedLimiterGrDb = LIMITER_BUDGET_DB)
                            AutomaticTrimState().applyAnalysis(uri.toString(), result, loud).trimDb
                        }
                        DspEngineBridge.setTrackTrimDb(trimDb)
                        runCatching {
                            PipelineLog.record(
                                applicationContext,
                                "playback=service_gain uriHash=" + PipelineLog.uriHash(uri.toString()) +
                                    " analyzed=" + (result != null) +
                                    " trimDb=" + trimDb +
                                    " targetLufs=" + settings.targetLufs +
                                    " limiterEnabled=" + settings.limiter.enabled
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun cachedResult(
        cache: AudioAnalysisCacheRepository,
        uri: Uri
    ): SetAnalysisResult? {
        val fingerprint = MediaStoreAudioFingerprintReader.read(applicationContext, uri) ?: return null
        val entry = cache.loudnessEntry(uri) ?: return null
        if (entry.sourceFingerprint != fingerprint.cacheKey() || !entry.analyzable) return null
        return cache.resultFrom(entry)?.takeIf { it.loudnessApplicable }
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
        const val LIMITER_BUDGET_DB = 6f
        // Pre-gain is -6 dB, so an unanalysed set plays 1 dB below the original.
        const val UNANALYZED_TRIM_DB = 5f
    }
}
