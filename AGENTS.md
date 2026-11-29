# GainBoy Engineering Rules

## Hard constraints
- Target at most 300 lines per Kotlin source file; more than 400 lines is a hard failure. Split files before reaching the hard limit.
- Everything under `dsp/` is platform-independent Kotlin: no Android, Media3, Compose, or UI imports. The sole named exception is `dsp/CustomDspAudioProcessor.kt`, which may import Media3 `BaseAudioProcessor` and the minimum required Media3 audio types.
- Every `processBlock()` implementation is zero-allocation: no object/array creation, boxing, collection operations that allocate, locks, logging, or I/O. Allocate filter state, delay lines, and scratch buffers in `configure()`.
- Keep slow `uiState` separate from high-frequency `meteringState`. Screens and navigation must not collect/read metering values; visualizers receive a provider lambda and read it only in the Canvas/draw phase.
- Preserve 1:1 naming correspondence between DSP stages, their UI controls/visualizers where applicable, and matching pure-JVM tests.
- Update this routing map in the same commit whenever a file is added, moved, or removed.

## Codebase routing map

| Responsibility | Exact source files |
|---|---|
| Android application entry | `app/src/main/java/io/github/mrlongnight/gainboy/MainActivity.kt` |
| DSP settings and contracts | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt` |
| DSP metering snapshot | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt` |
| Factory and custom presets model | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt` |
| DSP math | `dsp/math/BiquadFilter.kt` (P1a); `dsp/math/FftEngine.kt` (P1b) |
| DSP stage contract | `dsp/stages/DspStage.kt` (P1a) |
| Static EQ stage | `dsp/stages/StaticEqStage.kt` (P1a) |
| Lookahead limiter stage | `dsp/stages/LookaheadLimiterStage.kt` (P1a) |
| Metering tap stage | `dsp/stages/MeteringTapStage.kt` (P1a/P1b; FFT and dynamic telemetry) |
| Dynamic DSP stages | `dsp/stages/DynamicBalancerStage.kt`, `dsp/stages/SidechainAgcStage.kt` (P1b) |
| DSP chain/orchestration | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt` (P1a/P1b) |
| Media3 DSP adapter | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt` (P2; only DSP platform-import exception) |
| Playback service and engine bridge | `app/src/main/java/io/github/mrlongnight/gainboy/service/` (P2) |
| Preferences and serialization | `app/src/main/java/io/github/mrlongnight/gainboy/data/` (P3) |
| Player UI and metering state | `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/` (P3) |
| Theme and reusable controls | `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/`, `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/` (P4a/P4b) |
| Screens and navigation | `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/` (P4a/P4b/P5) |
| Live visualizers | `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/` (P5) |
| Set analysis | `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt` (P6) |
| Biquad and crossover tests | `app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt` (P1a) |
| Static EQ tests | `app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt` (P1a) |
| Lookahead limiter tests | `app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt` (P1a) |
| DSP chain tests | `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt` (P1a/P1b) |
| FFT and dynamics tests | `app/src/test/java/io/github/mrlongnight/gainboy/dsp/{FftEngine,DynamicBalancerStage,SidechainAgcStage}Test.kt` (P1b) |
| Pure-JVM data tests | `app/src/test/java/io/github/mrlongnight/gainboy/data/` (P3) |

## Audio-path rules
- Configure and preallocate filter state, delay lines, and scratch buffers outside audio callbacks.
- No Compose, Android, Media3 UI, disk, network, or logging calls from DSP math/stages.
- Prefer immutable settings snapshots and atomic handoff to the audio thread.
- Master bypass must preserve the exact input samples when bypass semantics require bit-identical output.
