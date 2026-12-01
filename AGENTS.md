# GainBoy Engineering Rules
## Maintainability guidance
- Aim for roughly 300 lines or fewer per Kotlin source file. This is a guideline, not a reason to split cohesive code artificially.
- More than 400 lines is a hard failure; document a structural reason before retaining an oversized file. Split files before reaching the hard limit.
- Everything under dsp/ is platform-independent Kotlin: no Android, Media3, Compose, or UI imports. The named exceptions are dsp/CustomDspAudioProcessor.kt (Media3 BaseAudioProcessor and minimum audio types) and dsp/SetAudioAnalyzer.kt (Android MediaExtractor/MediaCodec for sampled set decoding). Keep all other dsp/ code platform-independent.
- Every processBlock() implementation is zero-allocation: no object/array creation, boxing, collection operations that allocate, locks, logging, or I/O. Allocate filter state, delay lines, and scratch buffers in configure().
- Keep slow uiState separate from high-frequency meteringState. Screens and navigation must not collect/read raw metering values; visualizer composables may collect `StereoRmsEvents` with `collectAsStateWithLifecycle()`, immediately copy the audio-thread payload into immutable UI scalar state, and read that state only inside Canvas/draw. Other detailed telemetry remains behind provider lambdas and is read only in Canvas/draw.
- Never expose the audio thread's mutable double-buffer snapshot directly to a UI frame. Copy through the metering seqlock into preallocated UI-owned buffers before publishing to meteringState.
- Preserve 1:1 naming correspondence between DSP stages, their UI controls/visualizers where applicable, and matching pure-JVM tests.
- Update this routing map in the same commit whenever a file is added, moved, or removed.
## Audio-path rules
- Configure and preallocate filter state, delay lines, and scratch buffers outside audio callbacks.
- In `CustomDspAudioProcessor`, preallocate Media3's reusable output buffer during flush, cap each `queueInput()` output to `BLOCK_FRAMES`, and leave unconsumed input bytes for the next call; the 10 ms limiter tail must fit the same buffer.
- No Compose, Android, Media3 UI, disk, network, or logging calls from DSP math/stages.
- Prefer immutable settings snapshots and atomic handoff to the audio thread.
- Master bypass must preserve the exact input samples when bypass semantics require bit-identical output.
## Codebase routing map
| Responsibility | Exact source files |
|---|---|
| Android application entry | app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt |
| DSP settings, auto-level contracts and immutable cross-thread snapshots | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt (data contracts and freezeForHandoff) |
| DSP metering snapshot and stereo RMS event stream | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt; app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/StereoRmsEvents.kt (bounded replay=1, DROP_OLDEST); app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt (preallocated stereo buffers, 50 ms publication) |
| Factory and custom presets model | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt |
| PCM conversion helpers | app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmCodec.kt (P2) |
| DSP math | app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/BiquadFilter.kt (P1a); app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/FftEngine.kt (P1b) |
| DSP stage contract | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DspStage.kt (P1a) |
| Static EQ stage and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/StaticEqStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt (P1a/P4a) |
| Lookahead limiter and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/LookaheadLimiterStage.kt (4x cubic inter-sample peak estimation); app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt (P1a/P4a) |
| Dynamic Balancer stage and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DynamicBalancerStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/DynamicBalancerPanel.kt (P1b/P4b) |
| Sidechain AGC stage and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/SidechainAgcStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/SidechainAgcPanel.kt (P1b/P4b) |
| Full-band automatic loudness leveling | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/AutoLevelStage.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/AutoLevelStageTest.kt (transparent stereo-linked RMS gain only) |
| Metering tap stage | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt (P1a/P1b) |
| DSP chain/orchestration | app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt (P1a/P1b) |
| Media3 DSP adapter | app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt (P2; only DSP platform-import exception) |
| Playback service and engine bridge | app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt; app/src/main/java/io/github/mrlongnight/gainboy/service/DspEngineBridge.kt (P2) |
| Preferences and serialization | app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferenceKeys.kt; app/src/main/java/io/github/mrlongnight/gainboy/data/DspPresetSerializer.kt; app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferencesRepository.kt (P3; hidden audio URI persistence) |
| Calibration tone generation | app/src/main/java/io/github/mrlongnight/gainboy/data/CalibrationToneFile.kt (three fixed 1 kHz PCM reference levels) |
| Audio library and waveform sampling | app/src/main/java/io/github/mrlongnight/gainboy/data/AudioLibraryRepository.kt; app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformRepository.kt; app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlanner.kt (local library and deck waveform) |
| Player UI and metering state | app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiState.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt (P3/P6) |
| Player feature controllers | app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerMeteringController.kt (foreground-only 60 FPS metering); app/src/main/java/io/github/mrlongnight/gainboy/ui/state/AudioLibraryController.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/state/WaveformController.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/state/MediaItemFactory.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicy.kt (library, waveform and initial saved-queue restoration) |
| Media3 player UI mapping | app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiStateMapper.kt (maps Media3 player snapshots into slow UI state; no metering data) |
| Set-analysis lifecycle and failure handling | app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt; app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisWorker.kt (WorkManager decode, persistent non-analyzable marker); app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisTrackPolicyTest.kt (cancels stale work and skips known unsupported tracks) |
| Theme | app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Color.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Type.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Theme.kt (P4a) |
| Shared controls and preset bar | app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/CommonControls.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PresetBar.kt (P4a) |
| EQ and limiter controls | app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt (P4a) |
| Dynamics controls | app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/DynamicBalancerPanel.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/SidechainAgcPanel.kt (P4b) |
| Player, settings and app navigation | app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AppRoot.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/RackScreen.kt (legacy, not in navigation) |
| Audio browser and optional legacy deck | app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AudioLibraryPanel.kt (all MediaStore tracks, persistent per-track hiding); app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/WaveformDeck.kt (legacy, not in navigation) |
| Live visualizers | app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/VisualizerUtils.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/SpectrumVisualizer.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/DynamicBalancerMeter.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt (P5) |
| Set analysis | app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt; app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMath.kt; app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisResult.kt (P6; Android decoder adapter is a named platform exception) |
| DSP tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/FftEngineTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/DynamicBalancerStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/SidechainAgcStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/MeteringTapStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/AutoLevelStageTest.kt (P1a/P1b/P2/P5; full-band RMS leveler) |
| Serializer tests | app/src/test/java/io/github/mrlongnight/gainboy/data/DspPresetSerializerTest.kt (P3) |
| Saved-queue policy tests | app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicyTest.kt (P3) |
| DSP bridge tests | app/src/test/java/io/github/mrlongnight/gainboy/service/DspEngineBridgeTest.kt (P2 settings/metering handoff and attach/update consistency) |
| Architecture audit | app/src/test/java/io/github/mrlongnight/gainboy/GainBoyArchitectureAuditTest.kt (P6 source-boundary, realtime-path, lifecycle, build and routing-map checks) |
| Set-analysis tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMathTest.kt (P6) |
| Audio waveform planner tests | app/src/test/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlannerTest.kt |
