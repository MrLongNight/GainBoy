# GainBoy Engineering Rules

## Hard constraints
- Target at most 300 lines per Kotlin source file; more than 400 lines is a hard failure. Split files before reaching the hard limit.
- Everything under dsp/ is platform-independent Kotlin: no Android, Media3, Compose, or UI imports. The sole named exception is dsp/CustomDspAudioProcessor.kt, which may import Media3 BaseAudioProcessor and the minimum required Media3 audio types.
- Every processBlock() implementation is zero-allocation: no object/array creation, boxing, collection operations that allocate, locks, logging, or I/O. Allocate filter state, delay lines, and scratch buffers in configure().
- Keep slow uiState separate from high-frequency meteringState. Screens and navigation must not collect/read metering values; visualizers receive a provider lambda and read it only in the Canvas/draw phase.
- Preserve 1:1 naming correspondence between DSP stages, their UI controls/visualizers where applicable, and matching pure-JVM tests.
- Update this routing map in the same commit whenever a file is added, moved, or removed.

## Codebase routing map
| Responsibility | Exact source files |
|---|---|
| Android entry | app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt (P2 smoke UI; P4a replacement) |
| DSP settings | dsp/model/DspSettings.kt |
| DSP metering snapshot | dsp/model/DspMetering.kt |
| DSP presets | dsp/model/DspPresets.kt |
| PCM conversion helpers | dsp/PcmCodec.kt |
| DSP math | dsp/math/BiquadFilter.kt (P1a); dsp/math/FftEngine.kt (P1b) |
| DSP stage contract | dsp/stages/DspStage.kt (P1a) |
| Static EQ | dsp/stages/StaticEqStage.kt (P1a) |
| Lookahead limiter | dsp/stages/LookaheadLimiterStage.kt (P1a) |
| Metering tap | dsp/stages/MeteringTapStage.kt (P1a/P1b) |
| Dynamic DSP stages | dsp/stages/DynamicBalancerStage.kt, dsp/stages/SidechainAgcStage.kt (P1b) |
| DSP chain | dsp/DspChain.kt (P1a/P1b) |
| Media3 DSP adapter | dsp/CustomDspAudioProcessor.kt (P2; only DSP platform-import exception) |
| Playback service and bridge | service/PlaybackService.kt, service/DspEngineBridge.kt (P2) |
| P2 PCM tests | app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt |
| Preferences and serialization | data/ (P3) |
| Player UI and metering state | ui/state/ (P3) |
| Theme and reusable controls | ui/theme/, ui/controls/ (P4a/P4b) |
| Screens and navigation | ui/screens/ (P4a/P4b/P5) |
| Live visualizers | ui/visualizer/ (P5) |
| Set analysis | dsp/SetAudioAnalyzer.kt (P6) |
