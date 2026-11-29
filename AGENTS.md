# GainBoy Engineering Rules

## Hard constraints
- Keep Kotlin files below 300 lines where practical; 400 lines is an absolute limit.
- `dsp/` is pure Kotlin. The only Media3 adapter exception is `CustomDspAudioProcessor.kt`.
- Every `processBlock()` must be allocation-free: no object allocation, boxing, locks, or logging.
- Keep slow `uiState` separate from high-frequency `meteringState`. Visualizers read metering only inside Canvas/draw lambdas.
- Maintain 1:1 naming symmetry between `dsp/stages/`, `ui/controls/`, `ui/visualizer/`, and DSP tests.
- Update this routing map in the same commit as every added or moved file.

## Routing map
- App entry: `MainActivity.kt`
- DSP contracts: `dsp/model/DspSettings.kt`, `DspMetering.kt`, `DspPresets.kt`
- DSP math: `dsp/math/`
- DSP stages and orchestration: `dsp/stages/`, `dsp/DspChain.kt`
- Media3 integration: `dsp/CustomDspAudioProcessor.kt`
- Playback service and bridge: `service/`
- Persistence: `data/`
- UI state: `ui/state/`
- Theme and controls: `ui/theme/`, `ui/controls/`
- Screens and navigation: `ui/screens/`
- Visualizers: `ui/visualizer/`
- Pure JVM tests: `app/src/test/java/io/github/mrlongnight/gainboy/dsp/`

## Audio-path rules
- Configure and preallocate filter state, delay lines, and scratch buffers outside audio callbacks.
- No Compose, Android, Media3 UI, disk, network, or logging calls from DSP math/stages.
- Prefer immutable settings snapshots and atomic handoff to the audio thread.
