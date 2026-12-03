# GainBoy Engineering Guide

## Produktkontext
- GainBoy ist ein werbefreier Android-Player mit Echtzeit-DSP für lokale DJ-Sets (House/Techno, typischerweise 1–3 Stunden).
- Das Zielgerät hat einen sehr leisen Lineout; Ziel ist ein fester Gain pro Set aus gespeicherter Analyse.
- Der Limiter dient ausschließlich als Peak-Schutz; im Default findet keine Klangformung statt.
- Kein Netzwerkzugriff und keine Analytics.

## Verbindliche Audio- und DSP-Regeln
- Alles unter `dsp/` ist plattformunabhängiges Kotlin ohne Android-, Media3- oder Compose-Abhängigkeiten.
- Die einzigen Ausnahmen sind `CustomDspAudioProcessor` (Media3-`BaseAudioProcessor` und minimale Audio-Typen) und `SetAudioAnalyzer` (Android-`MediaExtractor`/`MediaCodec` für die Set-Decodierung).
- Jede `processBlock()`-Implementierung ist zero-allocation: keine Objekt-/Array-Erzeugung, Boxing, Collection-Operationen mit Allokationen, Locks, Logs oder I/O.
- Filterzustände, Delay-Lines und Scratch-Buffer werden außerhalb der Audio-Callbacks in `configure()` angelegt und vorallokiert.
- Master-Bypass muss bei aktiviertem Bypass bit-identische Eingangssamples ausgeben.
- Settings werden als unveränderliche Snapshots vorbereitet und atomar an den Audio-Thread übergeben; `processBlock()` bleibt lock-frei.
- `CustomDspAudioProcessor`: den wiederverwendbaren Media3-Output-Buffer während `flush()` vorallokieren; pro `queueInput()` höchstens `BLOCK_FRAMES` ausgeben; nicht konsumierte Input-Bytes für den nächsten Aufruf stehen lassen; der 10-ms-Limiter-Tail muss in denselben Buffer passen. Beide Adapterdateien `CustomDspAudioProcessor.kt` und `SetAudioAnalyzer.kt` bleiben jeweils unter 250 Zeilen; größere Hilfslogik wird in plattformunabhängige Top-Level-Dateien ausgelagert.

## Metering-Trennung
- Langsamer UI-Zustand bleibt getrennt von hochfrequentem `meteringState`.
- Screens und Navigation dürfen rohe Metering-Werte weder lesen noch sammeln.
- Visualizer sammeln ausschließlich das begrenzte `StereoRmsEvents`-Unit-Signal mit `collectAsStateWithLifecycle()`.
- Der Visualizer liest den sequenzgesicherten atomaren RMS/Peak-Snapshot auf dem Collector-Thread; unveränderliche Skalarwerte werden erst in Canvas/Draw gelesen.
- Andere detaillierte Telemetrie bleibt hinter Provider-Lambdas und wird ausschließlich in Canvas/Draw gelesen.
- Der veränderliche Double-Buffer-Snapshot des Audio-Threads wird nie direkt an einen UI-Frame gegeben.
- Vor der Veröffentlichung in `meteringState` wird über das Metering-Seqlock in vorallokierte, UI-eigene Buffer kopiert.

## Workflow
- Build und JVM-Tests: `./gradlew assembleDebug assembleRelease testDebugUnitTest` (JDK 17).
- Wenn Ausführen/Kompilieren nicht möglich ist, ist GitHub Actions „Android CI“ die einzige Verifikation.
- Nie auf den CI-Lauf des eigenen Commits warten oder pollen; vor dem nächsten Punkt den CI-Lauf des vorherigen Commits prüfen. Fehlgeschlagene Läufe anhand der Logs beheben.
- Commit-Präfixe: `feat:`, `fix:`, `chore:`.

## Code-Stil
- Lesbarkeit vor Zeilenzahl; eine Anweisung pro Zeile und explizite Imports.
- Maximal 120 Zeichen pro Zeile; keine Verdichtung, nur um Zeilenlimits einzuhalten.
- Richtwert etwa 300 Zeilen pro Datei; mehr als 400 Zeilen sind unzulässig.

## Persistenz
- Neue Felder in `DspSettings` erhalten immer abwärtskompatible Defaults.
- JSON-Decodierung verwendet `ignoreUnknownKeys`.
- Die Cache-Datenbank darf destruktiv migrieren; DataStore niemals.

## Tests
- Jede Logikänderung erhält einen passenden Pure-JVM-Test; kein Robolectric.
- Tests spiegeln die Namen der DSP-Stages und UI-Controls wider.
- Tests verwenden keine unnötig engen Toleranzen für numerische DSP-Ergebnisse.

## Bewusste Entscheidungen
- Audio-Offload bleibt deaktiviert.
- Float-Output bleibt bis zum erfolgreichen Gerätetest deaktiviert.
- Der Limiter ist immer die letzte DSP-Stufe.
- Advanced-DSP (EQ, Dynamic Balancer, Sidechain AGC) bleibt opt-in und standardmäßig aus.

## Nicht-Ziele
- Keine Werbung, kein Netzwerk und keine Analytics.
- Keine Live-Lautheitsregelung; der Gain kommt aus der gespeicherten Analyse.

## Design
- Standard für Neuinstallationen: `RETRO_GBC` mit `GBC_TEAL`; gespeicherte Nutzer-Auswahl hat Vorrang.
- Game-Boy-Color-Look mit klaren LCD-Flächen, eckigen Rahmen und horizontalen Segment-Levelmetern.
- Akzente in Oliv, Magenta und Amber; konkrete Werte stehen in `ui/theme/Color.kt`.
- Monospace-Schrift mit tabellarischen Ziffern für Zahlenwerte.
- Keine Retro-Verkleidung.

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
