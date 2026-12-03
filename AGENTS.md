# GainBoy Engineering Guide

## Verbindliche Einstiegsreihenfolge
- Vor Änderungen `README.md`, `docs/ARCHITECTURE.md` und `TODO.md` lesen; für Audio-, Playback-, Analyse- oder Release-Arbeit zusätzlich `docs/DEVICE_VALIDATION.md`.
- Quellcode und Tests unter `app/src/` sind die Implementierungswahrheit; betroffene Dokumentation im selben Commit aktualisieren.
- Der frühere P0–P6-Aufgabenplan ist keine aktuelle Spezifikation. Alte erledigte TODO-Schritte nicht erneut umsetzen.
- Pro Commit eine klar abgegrenzte Änderung; keine unabhängigen Refactorings mit Feature-Arbeit vermischen.

## Build- und Qualitäts-Gates
| Zweck | Befehl |
|---|---|
| Unit- und Architekturtests | `./gradlew testDebugUnitTest` |
| Debug-Build | `./gradlew assembleDebug` |
| Release-Build | `./gradlew assembleRelease` |
| Android Lint | `./gradlew lintDebug` |
| Gesamtes lokales Gate | `./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug` |

- GitHub Actions `Android CI` führt Build/Tests und danach `lintDebug` aus; beide Schritte sind blockierend.
- Vor dem nächsten Arbeitsschritt den CI-Status des vorherigen Commits einmal prüfen; laufende Jobs weder pollen noch als bestanden werten.
- Kein Build-, Test-, Lint- oder Geräte-Gate als bestanden melden, wenn es nicht tatsächlich ausgeführt wurde.
- Physische Geräteprüfungen sind separat; bei fehlender Hardware `NOT VERIFIED` dokumentieren, niemals aus JVM-Tests ableiten.

## Audio-, DSP- und Threading-Invarianten
- `dsp/math/` und `dsp/stages/` bleiben reines JVM-Kotlin ohne Android-/AndroidX-Abhängigkeiten.
- Android-/Media3-Adapter-Ausnahmen im DSP-Bereich sind ausschließlich `CustomDspAudioProcessor.kt` und `SetAudioAnalyzer.kt`.
- Der Audio-Thread und der gesamte von `processBlock()` erreichbare Aufrufpfad sind echtzeitkritisch: keine Allokationen, Arrays/Objekte, Boxing, Collection-Pipelines, Locks, Blocking, Logs oder I/O.
- Filter, Delay-Lines, Scratch- und PCM-Buffer außerhalb der Audio-Callbacks konfigurieren und vorallokieren.
- Settings als unveränderliche Snapshots vorbereiten und atomar veröffentlichen; keine gemeinsam veränderlichen UI-Objekte an den Audio-Thread übergeben.
- Master-Bypass muss Eingangssamples bit-identisch ausgeben; dafür bestehende Tests erhalten und bei Änderungen erweitern.
- DSP-Reihenfolge: Pre-Gain plus gespeicherter statischer Track-Trim, optional EQ/Dynamic-Balancer/Sidechain-AGC, Output-Trim, Lookahead-Limiter, danach Metering-Tap.
- Der Limiter bleibt die letzte klangverändernde Stufe; der Metering-Tap danach ist nur Messung.
- `automaticTrimDb` stammt aus der vollständigen gespeicherten Set-Analyse; keine Live-Auto-Loudness-Regelung einführen.
- Advanced-DSP bleibt opt-in und standardmäßig deaktiviert.
- `CustomDspAudioProcessor.kt` und `SetAudioAnalyzer.kt` bleiben jeweils unter 250 Zeilen; keine Kotlin-Datei darf 400 Zeilen überschreiten (300 als Refactoring-Richtwert).

## Metering, Persistenz und UI
- Langsamer Player-UI-State und hochfrequentes Metering getrennt halten; Screens/Navigation sammeln keine rohen Metering-Snapshots.
- Stereo-RMS/Peak über `StereoRmsEvents` (begrenztes `SharedFlow<Unit>` plus immutable Scalar-Snapshot) konsumieren.
- Detailliertes Metering nur über UI-eigene Snapshot-Kopien und Provider-Lambdas in Canvas/Draw lesen; Audio-Thread-Double-Buffer nie direkt an UI-Frames weitergeben.
- Neue persistierte Felder erhalten abwärtskompatible Defaults; JSON bleibt mit `ignoreUnknownKeys` tolerant.
- DataStore niemals destruktiv migrieren; destruktives Fallback ist ausschließlich für regenerierbare Room-Caches zulässig.
- Die zwei Hauptziele sind Player und Settings; Settings werden über die Aktion oben rechts geöffnet.
- UI-Defaults: `RETRO_GBC` plus `GBC_TEAL`; gespeicherte Nutzerwahl hat Vorrang. Theme-/Palette-Tokens liegen in `ui/theme/ThemeTokens.kt`.
- Audio-Offload und Float-Output bleiben deaktiviert, bis die konkrete Custom-DSP-Pipeline auf Zielgeräten validiert ist.

## Routing Map
- Bei jeder Kotlin-Datei-Neuanlage, Verschiebung oder Löschung diese Routing Map im selben Commit aktualisieren.
- Der Architekturtest `routingMapListsEverySourceAndMirroredTestFile()` ist das Vollständigkeits-Gate.

## Codebase Routing Map (exakte Dateizuordnung)

Die Verzeichnisgruppen beschreiben die Zuständigkeit; jede vorhandene Kotlin-Quelldatei ist darunter einzeln und mit ihrem vollständigen Repository-Pfad aufgeführt. Tests spiegeln dieselbe Paketstruktur. Bei jeder Datei-Neuanlage, Verschiebung oder Löschung muss diese Liste im selben Commit angepasst werden.

### Daten und MediaStore (`data/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisCacheRepository.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisDatabase.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisEntities.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioArtworkRepository.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioLibraryRepository.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioSourceFingerprint.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformRepository.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlanner.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/CalibrationToneFile.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/CalibrationTonePlan.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferenceKeys.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferencesRepository.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPresetSerializer.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/UiAppearanceSettings.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/MediaStoreAudioFingerprintReader.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/PendingAnalysisCounter.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/PendingAnalysisPolicy.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/data/WaveformPeakCodec.kt`

### DSP-Mathematik (`dsp/math/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/BiquadFilter.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/FftEngine.kt`

### DSP-Modelle (`dsp/model/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/StereoRmsEvents.kt`

### DSP-Stages (`dsp/stages/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DspStage.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DynamicBalancerStage.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/LookaheadLimiterStage.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/SidechainAgcStage.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/StaticEqStage.kt`

### DSP-Orchestrierung und Audio-Analyse (`dsp/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/ReusableOutputBufferPool.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/LoudnessAccumulator.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmCodec.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMath.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisResult.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisProgress.kt`

### Media3-Playback (`service/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/service/DspEngineBridge.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt`

### System-Boost (`systemboost/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPolicy.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPreferences.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostService.kt`

### UI-Einstieg (`ui/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt`

### UI-Steuerungen (`ui/controls/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/CommonControls.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/RetroControls.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/AppearanceSettingsPanel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/DynamicBalancerPanel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PresetBar.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/SidechainAgcPanel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt`

### UI-Screens (`ui/screens/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AppRoot.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/GainBoyBootAnimation.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AudioLibraryPanel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/LiveVisualizerHeader.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerNowPlaying.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/GainBoyBootChime.kt`

### UI-State und Controller (`ui/state/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/AudioLibraryController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/CalibrationController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/MediaItemFactory.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerPolicy.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerMeteringController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerQueueController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiState.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiStateMapper.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicy.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SystemBoostController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/UiAppearanceController.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/WaveformController.kt`

### UI-Theme (`ui/theme/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Color.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Theme.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/ThemeTokens.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Type.kt`

### UI-Visualizer (`ui/visualizer/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/DynamicBalancerMeter.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/RetroMetering.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/SpectrumVisualizer.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/StereoMeterScale.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/VisualizerUtils.kt`

### Hintergrund-Worker (`worker/`)
- `app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt`
- `app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisWorker.kt`

### Tests (Pure JVM und Architektur-Gates)

Tests mirror the source package structure. Die folgenden Testdateien bilden die jeweiligen Paketverträge ab:

- `app/src/test/java/io/github/mrlongnight/gainboy/GainBoyArchitectureAuditTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ReleaseArchitectureAuditTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/SetAnalysisArchitectureAuditTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/StereoRmsEventArchitectureTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/AudioSourceFingerprintTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlannerTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/CalibrationTonePlanTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/DspPresetSerializerTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/UiAppearanceSettingsTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/screens/GainBoyBootAnimationTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/GainBoyBootChimeTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/PendingAnalysisPolicyTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/data/WaveformPeakCodecTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DynamicBalancerStageTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/FftEngineTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/MeteringTapStageTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMathTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisProgressTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SidechainAgcStageTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/service/DspEngineBridgeTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPolicyTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/PlayerUiArchitectureAuditTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/controls/RetroControlsTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/theme/GainBoyThemeTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerPolicyTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicyTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisTrackPolicyTest.kt`
- `app/src/test/java/io/github/mrlongnight/gainboy/ui/visualizer/StereoMeterScaleTest.kt`
