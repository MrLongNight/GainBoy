# GainBoy

GainBoy is a local-first Android audio player for long-form DJ sets. It combines Media3 playback with a real-time DSP chain, waveform navigation, local loudness analysis and live audio metering.

| | |
|---|---|
| Application ID | `io.github.mrlongnight.gainboy` |
| Minimum Android version | Android 8.0 (API 26) |
| Compile / target SDK | 37.1 / 36 |
| Build JDK | JDK 25 (bytecode target 17) |
| Current version name | `0.1.0` |

## Product capabilities

### Local library and playback
- Browse local audio tracks discovered through MediaStore.
- Play through a Media3 `MediaSessionService` with persistent system media controls.
- Keep playback running when the UI moves to the background.
- Navigate long sets with a moving, bounded waveform excerpt, excerpt-local scrubbing and transport controls.
- Display embedded artwork in the player and library.

### Full-set analysis and static trim
- Decode the complete audio file sequentially with Android `MediaExtractor` / `MediaCodec`; the analysis does not sample a few representative windows.
- Calculate integrated loudness (LUFS), maximum sample peak and analysis metadata without retaining the complete decoded PCM stream.
- Run single-track or sequential library analysis with WorkManager, progress reporting and cancellation.
- Cache analysis results using a source fingerprint so changed files do not silently reuse stale measurements.
- Use cached measurements to calculate a static per-track input trim. This is not a continuous live loudness normalizer.

### DSP and metering
- Standard playback path includes input pre-gain, cached static track trim, output trim and a lookahead peak limiter.
- Optional advanced processing includes static EQ, a five-band Dynamic Balancer and sidechain AGC; these stages are off by default.
- Factory and custom DSP presets are persisted with DataStore.
- Live visualizers expose spectrum, five-band dynamics and stereo output RMS/peak telemetry.
- The calibration tool provides nine reference tones.
- Master bypass is required to preserve input samples bit-for-bit.

### Appearance and experimental features
- UI styles: Modern and Retro GBC. New installs default to Retro GBC / GBC Teal; stored user choices take precedence.
- Boot animation and boot sound can be configured independently.
- System Boost is an experimental, separate global Android audio effect. Behavior depends on the device and audio route; it is not part of the Media3 DSP chain.

## Navigation

The app has two main destinations: Player and Settings. Settings are opened from the action in the top-right corner of the app.

## Build and verification

Requirements: JDK 25 and an installed Android SDK.

Run the blocking checks locally:

```bash
./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug
```

Individual commands:

| Task | Command |
|---|---|
| JVM unit and architecture tests | `./gradlew testDebugUnitTest` |
| Debug APK | `./gradlew assembleDebug` |
| Release APK | `./gradlew assembleRelease` |
| Android Lint | `./gradlew lintDebug` |

The GitHub Actions workflow runs `assembleDebug assembleRelease testDebugUnitTest` and then `lintDebug`. Both steps are blocking. A lint failure fails the job and prevents the later APK-upload steps from running.

## APK outputs and signing

After an assemble task, Gradle copies the APK to:

- Debug: `app/build/outputs/versioned-apk/debug/GainBoy-v<versionName>-<versionCode>-debug.apk`
- Release: `app/build/outputs/versioned-apk/release/GainBoy-v<versionName>-<versionCode>-release.apk`

The version name is configured in `app/build.gradle.kts`. CI uses `GITHUB_RUN_NUMBER` as version code; local builds fall back to `1`.

Release signing is optional for local builds. Configure all four variables in the build environment to sign a release:

- `RELEASE_STORE_FILE`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Release builds enable code minification and resource shrinking.

## CI artifacts

The `Android CI` workflow runs on pushes to `main`, pull requests and manual dispatch. It uses JDK 25 for Gradle/AGP; application bytecode remains targeted to Java 17. It uploads:

- Debug APK when all preceding blocking steps succeed.
- Release APK when a release APK is produced.
- Unit-test reports when the job fails.
- Debug lint report after the lint step.

APK and report artifacts are retained for 30 days. Artifact names include the commit SHA.

## Documentation for coding agents

- [Agent instructions](AGENTS.md) — compact mandatory engineering constraints and build gates.
- [Source routing map](docs/SOURCE_ROUTING_MAP.md) — exact Kotlin source/test file ownership and paths.
- [Architecture reference](docs/ARCHITECTURE.md) — current component boundaries and data flows.
- [Device validation](docs/DEVICE_VALIDATION.md) — checks that CI and JVM tests cannot prove.
- [Open work](TODO.md) — current issues and deferred work.

Before a release, complete the [device validation checklist](docs/DEVICE_VALIDATION.md). CI success alone does not establish correct audio behavior on a physical device.
