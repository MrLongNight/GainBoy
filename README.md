# GainBoy

Ad-free Android local-audio player with real-time DSP, designed for long-form DJ sets.

## Current features

- Local audio library with folder browsing and multi-file document import
- Media3 playback service with persistent media controls and waveform-based navigation
- Static EQ, five-band dynamic balancer, sidechain AGC and lookahead limiter
- Factory/custom DSP presets with DataStore persistence
- Live spectrum, five-band dynamics and stereo output metering
- Representative-window set analysis with estimated loudness, RMS, peak/headroom and suggested input trim

## Build and test

Requires JDK 17 and the Android SDK.

```bash
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew testDebugUnitTest
```

## Validation status

Debug and minified release builds plus JVM unit tests are covered by GitHub Actions. A physical-device validation is still required before release for audible DSP quality, background playback, seeking and headset-removal behavior.

See [AGENTS.md](AGENTS.md) for the architecture boundaries, source routing map and realtime audio constraints.
