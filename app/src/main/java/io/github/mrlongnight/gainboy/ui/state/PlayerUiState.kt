package io.github.mrlongnight.gainboy.ui.state

import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspPresets
import io.github.mrlongnight.gainboy.dsp.model.DspSettings

/** Slow-changing screen state. Real-time DSP telemetry belongs only in meteringState. */
data class PlayerUiState(
    val trackTitle: String = "No track selected",
    val trackArtist: String = "",
    val currentTrackUri: String? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val queueIndex: Int = -1,
    val queue: List<QueueTrack> = emptyList(),
    val dspSettings: DspSettings = DspSettings(),
    val factoryPresets: List<DspPreset> = DspPresets.all,
    val customPresets: List<DspPreset> = emptyList(),
    val activeTab: PlayerTab = PlayerTab.PLAYER,
    val analysisStatus: String? = null,
    val analysisResult: SetAnalysisResult? = null,
    val pendingAnalysisCount: Int? = null,
    val isCalibrationToneActive: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val waveformWindowDurationMs: Long = 30_000L
)

data class QueueTrack(
    val mediaId: String,
    val title: String,
    val uri: String?,
    val durationMs: Long
)

enum class PlayerTab { PLAYER, SETTINGS }
