# GainBoy – P6-Abschlussaudit

Stand: 03.12.2026  
Branch: `main`  
Audit-Basis: Repository-Tree und aktuelle Dateien auf `main` beim Commit `57888683af61c41d93d25e35facbc7bbbc636760`

## Ergebnis

- Kotlin-Dateien gesamt: **109** (81 Produktionsdateien, 28 Testdateien).
- Hard-Limit: **keine Datei über 400 Zeilen**.
- Dateien über dem 300-Zeilen-Richtwert: **5**, alle innerhalb des Hard-Limits:
  - `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostService.kt`: 326 Zeilen
  - `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt`: 400 Zeilen
  - `app/src/test/java/io/github/mrlongnight/gainboy/GainBoyArchitectureAuditTest.kt`: 351 Zeilen
  - `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt`: 337 Zeilen
  - `app/src/test/java/io/github/mrlongnight/gainboy/ui/PlayerUiArchitectureAuditTest.kt`: 391 Zeilen
- Strenge P2/P6-Grenzen: `CustomDspAudioProcessor.kt` 235 Zeilen und `SetAudioAnalyzer.kt` 229 Zeilen (beide unter 250).
- `dsp/math/` und `dsp/stages/`: keine Android-/AndroidX-Imports im Quellcode gefunden; der Architekturtest erzwingt diese Grenze.
- Audio-Pfad: Der Architekturtest prüft `processBlock()` auf bekannte Allokations-, Blocking- und Logging-Muster. Der zusätzliche Quell-Audit fand in den geprüften `processBlock()`- und Compose-Canvas-Blöcken keine Treffer dieser verbotenen Muster. Das ist ein statischer Pattern-Audit, kein formaler Nachweis für jede mögliche JVM-Allokation.
- Routing Map: Die 109 Pfade sind in `AGENTS.md` einzeln aufgeführt; `routingMapListsEverySourceAndMirroredTestFile()` prüft die Vollständigkeit.
- Build-Gate: Dieser Bericht behauptet **keinen grünen Build**. Maßgeblich bleibt der GitHub-Actions-Lauf `Android CI` mit `assembleDebug assembleRelease testDebugUnitTest`. Frühere CI-Ausführungen enthielten sowohl externe Maven-Central-HTTP-429-Fehler als auch noch laufende Builds; der neue Compose-BOM-Stand muss über CI verifiziert werden.

## Vollständige Kotlin-Dateiliste

| Datei | Zeilen |
|---|---:|
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisCacheRepository.kt` | 105 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisDatabase.kt` | 35 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioAnalysisEntities.kt` | 49 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioArtworkRepository.kt` | 62 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioLibraryRepository.kt` | 82 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioSourceFingerprint.kt` | 11 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformRepository.kt` | 262 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlanner.kt` | 31 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/CalibrationToneFile.kt` | 77 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/CalibrationTonePlan.kt` | 31 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferenceKeys.kt` | 18 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferencesRepository.kt` | 167 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPresetSerializer.kt` | 32 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/MediaStoreAudioFingerprintReader.kt` | 45 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/PendingAnalysisCounter.kt` | 44 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/PendingAnalysisPolicy.kt` | 37 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/WaveformPeakCodec.kt` | 32 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt` | 235 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt` | 262 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/LoudnessAccumulator.kt` | 237 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmCodec.kt` | 106 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/ReusableOutputBufferPool.kt` | 27 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMath.kt` | 34 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisProgress.kt` | 30 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisResult.kt` | 11 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt` | 229 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/BiquadFilter.kt` | 118 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/FftEngine.kt` | 154 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt` | 97 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt` | 77 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt` | 89 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/StereoRmsEvents.kt` | 92 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DspStage.kt` | 11 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DynamicBalancerStage.kt` | 166 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/LookaheadLimiterStage.kt` | 171 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt` | 253 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/SidechainAgcStage.kt` | 135 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/StaticEqStage.kt` | 131 |
| `app/src/main/java/io/github/mrlongnight/gainboy/service/DspEngineBridge.kt` | 56 |
| `app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt` | 91 |
| `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPolicy.kt` | 10 |
| `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPreferences.kt` | 11 |
| `app/src/main/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostService.kt` | 326 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt` | 64 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/CommonControls.kt` | 48 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/DynamicBalancerPanel.kt` | 60 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt` | 25 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PresetBar.kt` | 49 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/SidechainAgcPanel.kt` | 45 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt` | 37 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AppRoot.kt` | 72 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AudioLibraryPanel.kt` | 151 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/LiveVisualizerHeader.kt` | 89 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerNowPlaying.kt` | 215 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt` | 98 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/SettingsScreen.kt` | 216 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/AudioLibraryController.kt` | 165 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/CalibrationController.kt` | 160 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/MediaItemFactory.kt` | 33 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerController.kt` | 44 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerPolicy.kt` | 18 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerMeteringController.kt` | 48 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerQueueController.kt` | 97 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiState.kt` | 38 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiStateMapper.kt` | 37 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt` | 400 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicy.kt` | 16 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisBatchController.kt` | 75 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisController.kt` | 159 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/SystemBoostController.kt` | 146 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/WaveformController.kt` | 141 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Color.kt` | 7 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Theme.kt` | 12 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Type.kt` | 15 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/DynamicBalancerMeter.kt` | 100 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt` | 221 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/SpectrumVisualizer.kt` | 61 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/StereoMeterScale.kt` | 38 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/VisualizerUtils.kt` | 106 |
| `app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisBatchWorker.kt` | 240 |
| `app/src/main/java/io/github/mrlongnight/gainboy/worker/SetAnalysisWorker.kt` | 154 |
| `app/src/test/java/io/github/mrlongnight/gainboy/GainBoyArchitectureAuditTest.kt` | 351 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ReleaseArchitectureAuditTest.kt` | 127 |
| `app/src/test/java/io/github/mrlongnight/gainboy/SetAnalysisArchitectureAuditTest.kt` | 121 |
| `app/src/test/java/io/github/mrlongnight/gainboy/StereoRmsEventArchitectureTest.kt` | 40 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/AudioSourceFingerprintTest.kt` | 33 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/AudioWaveformWindowPlannerTest.kt` | 58 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/CalibrationTonePlanTest.kt` | 39 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/DspPresetSerializerTest.kt` | 92 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/PendingAnalysisPolicyTest.kt` | 42 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/WaveformPeakCodecTest.kt` | 33 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt` | 81 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt` | 268 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt` | 337 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DynamicBalancerStageTest.kt` | 140 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/FftEngineTest.kt` | 47 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt` | 136 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/MeteringTapStageTest.kt` | 170 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMathTest.kt` | 121 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisProgressTest.kt` | 37 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SidechainAgcStageTest.kt` | 171 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt` | 99 |
| `app/src/test/java/io/github/mrlongnight/gainboy/service/DspEngineBridgeTest.kt` | 71 |
| `app/src/test/java/io/github/mrlongnight/gainboy/systemboost/SystemBoostPolicyTest.kt` | 17 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ui/PlayerUiArchitectureAuditTest.kt` | 391 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/PendingAnalysisBannerPolicyTest.kt` | 26 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SavedQueueRestorePolicyTest.kt` | 28 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ui/state/SetAnalysisTrackPolicyTest.kt` | 90 |
| `app/src/test/java/io/github/mrlongnight/gainboy/ui/visualizer/StereoMeterScaleTest.kt` | 48 |

## Noch offen / nicht durch Quell-Audit ersetzbar

- System-Boost Weg B (sessionbasierte AudioEffect-Broadcast-Integration) ist nicht umgesetzt; Weg A mit `LoudnessEnhancer(0)` ist vorhanden.
- Hardwaretests: Hintergrund-Playback, Seeking ohne Knacksen, Abziehen von Kopfhörern, Gain/Limiter-Verhalten, System-Boost auf konkretem Android-Gerät und herstellerspezifische Energiesparregeln. In der aktuellen Build-Umgebung sind weder `adb`, Android SDK noch ein Emulator-/Autonom-Runner installiert; dieser Teil konnte daher nicht ausgeführt werden.
- Für Play Console muss der konkrete `specialUse`-Foreground-Service-Zweck zusätzlich in der Play Console deklariert und geprüft werden.

