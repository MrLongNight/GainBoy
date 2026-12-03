# GainBoy

GainBoy is an ad-free Android player for local audio and long-form DJ sets. It combines Media3 playback with a real-time DSP chain, waveform navigation, album artwork and live audio metering.

**Application ID:** `io.github.mrlongnight.gainboy`  
**Platform:** Android 8.0 (API 26) and newer  
**Build toolchain:** JDK 17, Android SDK, Gradle wrapper  
**Current app version:** `0.1.0`

## Features

### Player and library

- Browse local audio files and import multiple documents.
- Play local tracks through a Media3 playback service with persistent media controls.
- Navigate long sets with a waveform, seek bar and transport controls (previous, −30 s, play/pause, +30 s, next).
- Display embedded album artwork in the player and as compact artwork thumbnails in the library.
- Keep playback and audio processing available through the playback service when the app is in the background.

### Audio processing

- Automatic loudness leveling and output lookahead limiting are available in the standard playback chain.
- Optional advanced processing can be enabled in Settings: static EQ, five-band Dynamic Balancer and sidechain AGC.
- Factory and custom DSP presets are persisted with DataStore.
- Live visualizers show spectrum, five-band dynamics and stereo output metering.
- A calibration-tone tool provides nine reference tones for device/output checks.
- Set analysis samples representative sections of a track and can suggest an input trim.

### App navigation and version

- The player is the main screen. Open **EINSTELLUNGEN** from the top-right corner.
- The Settings screen displays the app version and build number.
- The bottom navigation bar has been removed.

## Build

The project requires JDK 17 and an installed Android SDK.

Build the debug and release variants:

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Run the JVM unit tests:

```bash
./gradlew testDebugUnitTest
```

Run the same blocking checks used by CI:

```bash
./gradlew assembleDebug assembleRelease testDebugUnitTest
```

## APK names and locations

The Gradle build creates versioned APK copies after each assemble task:

- Debug: `app/build/outputs/versioned-apk/debug/GainBoy-v<versionName>-<versionCode>-debug.apk`
- Release: `app/build/outputs/versioned-apk/release/GainBoy-v<versionName>-<versionCode>-release.apk`

The current version name is configured as `0.1.0` in `app/build.gradle.kts`. The version code uses `GITHUB_RUN_NUMBER` in GitHub Actions and falls back to `1` for local builds.

GitHub Actions uploads the debug APK as an installable artifact and uploads the release APK when that file is produced. Artifact names include the commit SHA. APK artifacts are retained for 30 days.

For a signed release, configure these environment variables in the build environment:

- `RELEASE_STORE_FILE`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

## CI

The Android CI workflow runs on pushes to `main`, pull requests and manual dispatch. Its blocking build step runs:

```bash
./gradlew assembleDebug assembleRelease testDebugUnitTest
```

Debug lint runs afterward as a non-blocking check. Test reports are uploaded when the blocking build fails; APKs and lint reports are uploaded as workflow artifacts when available.

## Architecture and development rules

See [AGENTS.md](AGENTS.md) for the source routing map and mandatory engineering constraints, including:

- Platform-independent DSP code boundaries and the explicitly permitted adapter exceptions.
- Zero-allocation requirements for audio-thread `processBlock()` methods.
- Separation of UI state from high-frequency metering state.
- Master-bypass signal integrity and DSP test expectations.
- File-size guidance and routing-map maintenance.

## Device validation before release

CI builds and JVM tests do not replace physical-device testing. Before a release, verify at least:

- Audible DSP behavior and limiter protection with representative audio.
- Background playback and persistent media controls.
- Seeking and track switching without clicks or playback stalls.
- Headphone removal/audio-focus behavior.
- Runtime audio permission grant and denial flows.
- Output levels and calibration behavior on the target device.
