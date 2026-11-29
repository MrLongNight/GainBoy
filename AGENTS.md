# GainBoy Engineering Rules
## Hard constraints
- Target at most 300 lines per Kotlin source file; more than 400 lines is a hard failure. Split files before reaching the hard limit.
- Everything under dsp/ is platform-independent Kotlin: no Android, Media3, Compose, or UI imports. The sole named exception is dsp/CustomDspAudioProcessor.kt, which may import Media3 BaseAudioProcessor and the minimum required Media3 audio types.
- Every processBlock() implementation is zero-allocation: no object/array creation, boxing, collection operations that allocate, locks, logging, or I/O. Allocate filter state, delay lines, and scratch buffers in configure().
- Keep slow uiState separate from high-frequency meteringState. Screens and navigation must not collect/read metering values; visualizers receive a provider lambda and read it only in the Canvas/draw phase.
- Preserve 1:1 naming correspondence between DSP stages, their UI controls/visualizers where applicable, and matching pure-JVM tests.
- Update this routing map in the same commit whenever a file is added, moved, or removed.
## Audio-path rules
- Configure and preallocate filter state, delay lines, and scratch buffers outside audio callbacks.
- No Compose, Android, Media3 UI, disk, network, or logging calls from DSP math/stages.
- Prefer immutable settings snapshots and atomic handoff to the audio thread.
- Master bypass must preserve the exact input samples when bypass semantics require bit-identical output.
## Codebase routing map
| Responsibility | Exact source files |
|---|---|
| Android application entry | app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt (P2/P4a) |
| DSP settings and contracts | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt |
| DSP metering snapshot | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt |
| Factory and custom presets model | app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt |
| PCM conversion helpers | app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmCodec.kt (P2) |
| DSP math | app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/BiquadFilter.kt (P1a); app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/FftEngine.kt (P1b) |
| DSP stage contract | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DspStage.kt (P1a) |
| Static EQ stage and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/StaticEqStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt (P1a/P4a) |
| Lookahead limiter and controls | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/LookaheadLimiterStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt (P1a/P4a) |
| Metering tap stage | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt (P1a/P1b) |
| Dynamic DSP stages | app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DynamicBalancerStage.kt; app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/SidechainAgcStage.kt (P1b) |
| DSP chain/orchestration | app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt (P1a/P1b) |
| Media3 DSP adapter | app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt (P2; only DSP platform-import exception) |
| Playback service and engine bridge | app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt; app/src/main/java/io/github/mrlongnight/gainboy/service/DspEngineBridge.kt (P2) |
| Preferences and serialization | app/src/main/java/io/github/mrlongnight/gainboy/data/ (P3) |
| Player UI and metering state | app/src/main/java/io/github/mrlongnight/gainboy/ui/state/ (P3) |
| Theme | app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/ (P4a) |
| Shared controls and preset bar | app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/CommonControls.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PresetBar.kt (P4a) |
| EQ and limiter controls | app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt (P4a) |
| Deck, rack and app navigation | app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/RackScreen.kt; app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AppRoot.kt (P4a) |
| Live visualizers | app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/ (P5) |
| Set analysis | app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt (P6) |
| Biquad and crossover tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt (P1a) |
| Static EQ tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt (P1a) |
| Lookahead limiter tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt (P1a) |
| DSP chain tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt (P1a/P1b) |
| FFT and dynamics tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/FftEngineTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/DynamicBalancerStageTest.kt; app/src/test/java/io/github/mrlongnight/gainboy/dsp/SidechainAgcStageTest.kt (P1b) |
| PCM conversion tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt (P2) |
| Serializer tests | app/src/test/java/io/github/mrlongnight/gainboy/data/DspPresetSerializerTest.kt (P3) |
