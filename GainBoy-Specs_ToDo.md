# GainBoy – Kompletter Build-Plan & Agent-Prompts (P0–P6)

- **App-Name:** GainBoy
- **Package / ApplicationId:** `io.github.mrlongnight.gainboy`
- **Spielregel:** Pro Durchlauf exakt **einen** Prompt ausführen. Erst wenn das zugehörige Gate (Build + Tests) grün ist, committen und zum nächsten Prompt übergehen.

---

## Prompt P0 – Fundament, Regeln (`AGENTS.md`) & Datenverträge

Erstelle ein brandneues, sauber strukturiertes Android-Projekt (Kotlin, Jetpack Compose, Material 3, minSdk 26, targetSdk 35) für die werbefreie Audio-Player- und Echtzeit-DSP-App "GainBoy" mit dem Basis-Paket `io.github.mrlongnight.gainboy`.

Noch KEINE DSP-Logik und noch KEINE UI-Screens implementieren – nur Fundament, Build-Setup, Leitplanken und Datenmodelle.

Aufgaben:
1. Gradle-Setup (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`):
   - `applicationId = "io.github.mrlongnight.gainboy"`, `app_name = "GainBoy"`.
   - Dependencies: Jetpack Compose BOM + Material 3, Media3 (`exoplayer`, `session`, `common`), DataStore Preferences, `kotlinx-serialization-json`, Coroutines, JUnit4.
   - Permissions: `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion = 32`), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.
   - Release-Build mit R8/Minify und sauberer `proguard-rules.pro` vorbereiten.
2. Erstelle `AGENTS.md` im Root mit verbindlichen Regeln:
   - Max. 300 Zeilen pro `.kt`-Datei (Hard-Limit 400).
   - `dsp/` bleibt zu 100 % frei von Android-, Media3-UI- oder Compose-Imports (einzige Ausnahme: `CustomDspAudioProcessor.kt` für Media3 `BaseAudioProcessor`).
   - Zero-Allocation-Pflicht in allen `processBlock()`-Methoden (keine Objekt-Allokation, kein Boxing, keine Locks, kein Logging).
   - Strikte Dual-State-Trennung: langsamer `uiState` getrennt von hochfrequentem `meteringState` (Visualizer lesen nur per Lambda erst in der `Canvas`-Draw-Phase).
   - 1:1 Namens-Symmetrie zwischen `dsp/stages/`, `ui/controls/`, `ui/visualizer/` und `test/.../dsp/`.
   - **Codebase Routing Map** mit exakter Datei-Zuordnung (muss bei jeder neuen/verschobenen Datei im selben Schritt aktualisiert werden).
3. Erstelle unter `io.github.mrlongnight.gainboy.dsp.model` drei reine Kotlin-Dateien:
   - `DspSettings.kt`: Immutable `@Serializable` Data-Classes für `DspSettings` (Master-Bypass, Pre-Gain, Output-Trim), `StaticEqSettings` (Sub-Bass-Shelf + parametrische Bänder, strikt getrennt von Loudness), `DynamicBalancerSettings` (5-Band Zielkurve, Strength, Attack/Release, DJ-Break- & Band-Kill-Freeze-Thresholds), `SidechainAgcSettings` (Target LUFS/RMS, Sidechain-HPF-Frequenz, Max-Boost, Attack/Release, Freeze-Threshold), `LookaheadLimiterSettings` (Ceiling dBTP, Drive/Makeup, Lookahead ms, Release ms).
   - `DspMetering.kt`: Flache, wiederverwendbare Snapshot-Struktur für Display-FFT-Bins, Input/Output Peak & RMS (L/R), Short-Term LUFS, Limiter-GR, AGC-Gain, 5-Band-Balancer-Gains sowie Break- und Band-Kill-Freeze-Flags.
   - `DspPresets.kt`: `DspPreset`-Modell + 4 sinnvolle Factory-Presets (`FLAT REF`, `CLUB SUB`, `DUB VINYL`, `POCKET LOUD`) mit sauber getrennter EQ- und Loudness-Logik.

Gate: `./gradlew assembleDebug` muss fehlerfrei durchlaufen.

---

## Prompt P1a – DSP Basis-Kette (EQ, Limiter, Basis-Metering) + Pure-JVM-Tests

Implementiere den ersten Teil des plattformunabhängigen DSP-Kerns unter `io.github.mrlongnight.gainboy.dsp` inklusive Pure-JVM-Unit-Tests (OHNE Robolectric, OHNE Android-Abhängigkeiten).

KRITISCHE CONSTRAINTS:
- Null Heap-Allokationen innerhalb von `processBlock(...)` (alle Filter-Zustände, Delay-Lines und Scratch-Puffer werden in `configure(sampleRate, channelCount)` vorallokiert).
- One-Pole Parameter-Smoothing für Gain-Änderungen (kein Knacksen beim Regeln).
- Strikte NaN-/Inf-Absicherung und Denormal-Schutz.
- Jede Datei unter 300 Zeilen.

Aufgaben:
1. `dsp/math/BiquadFilter.kt`: RBJ-Biquads (LowShelf, HighShelf, Peaking, HighPass, LowPass) sowie 4th-Order Linkwitz-Riley-Crossover-Paar (für P1b vorbereitet).
2. `dsp/stages/DspStage.kt`: Interface mit `configure(sampleRate: Int, channelCount: Int)`, `reset()`, `processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings)`.
3. `dsp/stages/StaticEqStage.kt`: Statischer EQ inkl. druckvollem Sub-Bass-Shelf und parametrischen Bändern.
4. `dsp/stages/LookaheadLimiterStage.kt`: Stereo-gekoppelter Lookahead-Limiter mit vorallokiertem Ringpuffer, Drive/Makeup, sanfter Gain-Reduktion und hartem Ceiling-Schutz (Ausgang darf Ceiling nie überschreiten).
5. `dsp/stages/MeteringTapStage.kt`: Lock-free Extraktion von Input/Output Peak, RMS, vereinfachtem Short-Term LUFS und Limiter-GR in einen vorallokierten Double-Buffer/`AtomicReference`-Snapshot (inkl. `meteringEnabled`-Schalter; FFT-Slot bereits sauber vorgesehen).
6. `dsp/DspChain.kt`: Sequenzieller Orchestrator (Pre-Gain → StaticEq → [Slot für DynamicBalancer & SidechainAgc] → LookaheadLimiter → MeteringTap) mit atomarem Settings-Tausch (`AtomicReference<DspSettings>`) und klickfreiem Master-Bypass.
7. Pure-JVM-Tests unter `app/src/test/java/io/github/mrlongnight/gainboy/dsp/`:
   - `BiquadFilterTest.kt`, `StaticEqStageTest.kt`, `LookaheadLimiterStageTest.kt`, `DspChainTest.kt`.
   - Verifiziere explizit: Master-Bypass liefert bit-identisches Signal, Sinus-/Impuls-Signale bleiben strikt unter Limiter-Ceiling, 0 NaN/Inf bei Clipping/Stille/Sample-Rate-Wechsel (44.1 kHz <-> 48 kHz).
8. Aktualisiere die Routing Map in `AGENTS.md`.

Gate: `./gradlew testDebugUnitTest` komplett grün (< 5 Sekunden).

---

## Prompt P1b – DSP Dynamik-Stufen (5-Band Balancer, Sidechain-AGC, 2048-FFT) + Pure-JVM-Tests

Erweitere den verifizierten DSP-Kern um die Dynamik-Stufen und die 2048-Sample-FFT – weiterhin 100 % reines Kotlin, Zero-Allocation im Audio-Pfad, jede Datei unter 300 Zeilen.

Aufgaben:
1. `dsp/math/FftEngine.kt`: Zero-Allocation In-Place 2048-Sample Radix-2 FFT mit vorberechnetem Hann-Window und logarithmischem Mapping auf Display-Bins (20 Hz – 20 kHz).
2. `dsp/stages/DynamicBalancerStage.kt`:
   - Phasenstabile 5-Band-Aufteilung (Sub, Low, Low-Mid, High-Mid, High) über Linkwitz-Riley-Crossover aus `BiquadFilter.kt`.
   - Spektraler Ausgleich Richtung Zielkurve mit konfigurierbarer Strength, Attack und Release.
   - **DJ-Break-Freeze:** Fällt der Gesamtpegel im Break unter den Threshold, frieren alle Band-Gains ein (kein Hochziehen von Rauschen/Breakdowns).
   - **Band-Kill-Freeze:** Bricht ein einzelnes Band isoliert stark weg (DJ-Isolator/EQ-Kill), friert dieses Band seinen Gain ein, statt gegen den DJ anzukämpfen.
   - Exportiert aktuelle 5-Band-Gains und Freeze-Flags allokationsfrei für `MeteringTapStage`.
3. `dsp/stages/SidechainAgcStage.kt`:
   - Auto-Loudness mit einstellbarem Sidechain-Highpass-Filter (Standard z. B. 120–180 Hz), damit harter Sub-Bass nicht den Rest des Tracks wegdrückt.
   - Musikalische, langsame Regelung mit `maxBoostDb` und Silence-/Break-Freeze.
4. Integration in `DspChain.kt` (Pre-Gain → StaticEq → DynamicBalancer → SidechainAgc → LookaheadLimiter → MeteringTap) und Aktivierung der `FftEngine` in `MeteringTapStage.kt` (wird bei `meteringEnabled == false` komplett übersprungen).
5. Pure-JVM-Tests unter `app/src/test/java/io/github/mrlongnight/gainboy/dsp/`:
   - `FftEngineTest.kt` (erkennt 100 Hz und 1 kHz Sinus im korrekten Bin).
   - `DynamicBalancerStageTest.kt` (Linkwitz-Riley-Summierung bei 0 dB Gain bleibt flat ±0.3 dB; Break-Stille und isolierter Band-Kill frieren Gains nachweislich ein).
   - `SidechainAgcStageTest.kt` (starker 40 Hz Sub-Sinus triggert bei 150 Hz Sidechain-HPF keine starke Ducking-Reduktion; leises Signal wird sauber angehoben).
   - `DspChainTest.kt` um vollständige Pipeline-Checks ergänzen.
6. Aktualisiere die Routing Map in `AGENTS.md`.

Gate: `./gradlew testDebugUnitTest` komplett grün.

---

## Prompt P2 – Media3 Audio-Engine, PlaybackService & früher Geräte-Hörtest

Verbinde `DspChain` mit Media3 ExoPlayer und erstelle eine minimale, funktionale Smoke-Test-UI, damit wir Audio-Qualität, Background-Playback und Spulen sofort auf dem echten Gerät verifizieren können.

Aufgaben:
1. `dsp/CustomDspAudioProcessor.kt` (< 250 Zeilen):
   - Erbt von Media3 `BaseAudioProcessor`.
   - Akzeptiert PCM 16-bit und PCM Float (Stereo & Mono), konvertiert allokationsfrei in vorallokierte `FloatArray`-Blockpuffer, ruft `DspChain.processBlock(...)` auf und schreibt in den Output-`ByteBuffer`.
   - Klickfreies `onFlush()` (sauberes Reset der Delay-/Filter-States beim Seeking), sauberes `onReset()` / `onConfigure()`.
2. `service/DspEngineBridge.kt`: Schlankes, thread-sicheres Singleton/Bridge-Objekt zur Übergabe von `DspSettings`, `setMeteringActive(Boolean)` und `readMeteringSnapshot()` ohne Activity-/Context-Leaks.
3. `service/PlaybackService.kt`:
   - Media3 `MediaSessionService` mit ExoPlayer + `DefaultRenderersFactory`, die `CustomDspAudioProcessor` einhängt und **Audio-Offload explizit deaktiviert**, damit der DSP immer aktiv greift.
   - `AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_MUSIC)`, `handleAudioFocus = true`, `handleAudioBecomingNoisy = true`.
   - Service sauber in `AndroidManifest.xml` registrieren (inkl. MediaSession-Intent-Filter und `foregroundServiceType="mediaPlayback"`).
4. Temporäre, minimale Smoke-Test-UI in `ui/MainActivity.kt` (< 120 Zeilen):
   - Nur 4 Elemente: Button „Audio-Datei wählen“ (`OpenDocument`), Play/Pause-Button, Master-Bypass-Toggle und ein Pre-Gain-Slider – rein zum sofortigen Hörtest auf dem Gerät (wird in P4a durch das echte UI ersetzt).
5. Unit-Test für PCM16 <-> Float Konvertierung und ungerade Buffer-Größen in `CustomDspAudioProcessorTest.kt`.
6. Aktualisiere `AGENTS.md`.

Gate: `./gradlew assembleDebug testDebugUnitTest` grün + manueller Hörtest auf echtem Gerät (Hintergrund-Playback, Spulen ohne Knacksen, Kopfhörer-Abziehen pausiert, Gain/Limiter hörbar sauber).

---

## Prompt P3 – Persistenz (`data/`) & Dual-State ViewModel (`ui/state/`)

Implementiere die Persistenz-Schicht und das State-Management mit strikter Trennung zwischen langsamem UI-State und hochfrequentem Metering-State.

Aufgaben:
1. `data/DspPreferenceKeys.kt`: DataStore-Keys für aktive `DspSettings`, Custom-Presets und zuletzt geladene Track-URIs.
2. `data/DspPresetSerializer.kt`: Fehlertolerante JSON-Serialisierung via `kotlinx.serialization` (`ignoreUnknownKeys = true`, sauberer Fallback auf Defaults bei korrupten Daten).
3. `data/DspPreferencesRepository.kt`: Flows für `DspSettings`, `List<DspPreset>` und letzte URIs; debounced Save-Funktion (~300 ms), damit Slider-Ziehen nicht permanent auf Flash schreibt.
4. `ui/state/PlayerUiState.kt`: Immutable Data-Class für Track-Metadaten (Titel, Dauer, Position, `isPlaying`, Queue-Index/Liste), aktive `DspSettings`, Presets (Factory + Custom), aktiven Tab und optionalen Analyse-Status. Enthält **KEINE** FFT- oder Echtzeit-Meter-Daten!
5. `ui/state/PlayerViewModel.kt` (< 280 Zeilen):
   - Verbindet sich per Media3 `MediaController` mit `PlaybackService` (Play/Pause, Seek, `-30s`/`+30s`, Prev/Next, Laden mehrerer Dateien über `OpenMultipleDocuments` mit persistenter URI-Permission).
   - Wendet `DspSettings`-Updates **sofort** auf `DspEngineBridge` an (verzögerungsfreies Hören) und speichert sie debounced im Repository.
   - Separater `meteringState: StateFlow<DspMetering>` gespeist über einen kontrollierten Loop (~45–60 FPS), der **ausschließlich** läuft, wenn `setUiForeground(true)` aktiv ist (setzt gleichzeitig `DspEngineBridge.setMeteringActive(Boolean)`).
   - Explizit keine Feedback-Schleifen zwischen Repository, ViewModel und Engine.
6. Unit-Tests unter `app/src/test/java/io/github/mrlongnight/gainboy/data/`:
   - `DspPresetSerializerTest.kt` (Roundtrip aller Felder, Custom-Presets, Fallback bei defektem JSON).
7. Aktualisiere `AGENTS.md`.

Gate: `./gradlew assembleDebug testDebugUnitTest` grün.

---

## Prompt P4a – MVP-UI (Deck, Preset-Bar, Static EQ & Limiter)

Ersetze die temporäre Smoke-Test-UI durch das echte, modulare Jetpack-Compose-UI für "GainBoy" (Dynamik-Panels folgen in P4b, Live-Visualizer in P5).

Design-Richtung ("Modern Audio Tool, nur grob inspiriert von Game Boy & Nintendo-UI"):
- KEIN pixeliges Retro-Cosplay, keine Fake-Gehäuseschrauben, keine unleserlichen 8-Bit-Schriften.
- Stattdessen die beste Nintendo-/Handheld-DNA modern und clean übersetzt:
  * Dunkles, klares Fundament: Hintergrund `#14171B`, Karten `#1E2228`, knackige 1dp-Konturen `#2E343E`, saubere 8dp-Radien.
  * Sofort verständliche, spielbare Farbcodes: Gedämpftes Game-Boy-Oliv (`#9BBC0F`) für aktive Audio-Werte/Status, klassisches Nintendo-Magenta/Rot (`#D1345B`) für Play/Pause und aktive Haupt-Toggles, warmes Amber (`#E0A42B`) für Limiter/Freeze-Hinweise.
  * Taktile, großzügige Bedienelemente mit starkem visuellen Active-Feedback (griffige `-30s` / `+30s` / Prev / Next Tasten, markanter Play/Pause-Button).
  * Typografie: Monospace mit tabellarischen Ziffern (`fontFeatureSettings = "tnum"`) für alle dB-, Hz-, LUFS- und Zeitcodes; moderne, sehr gut lesbare Sans-Serif für Labels.

Aufgaben (jede Datei unter 300 Zeilen):
1. `ui/theme/`: `Color.kt`, `Type.kt`, `Theme.kt`.
2. `ui/controls/CommonControls.kt`: `DspModuleCard` (mit eigenem Bypass-Switch), `PrecisionSlider` (präzise Steuerung, Monospace-Wert + Einheit, Doppel-Tippen zum Reset auf Default), `TactileChip`.
3. `ui/controls/PresetBar.kt`: Horizontal scrollbare Preset-Chips (Factory + Custom), Speichern-/Löschen-Dialog für eigene Presets und prominenter Master-DSP-Bypass-Switch.
4. `ui/controls/StaticEqPanel.kt`: Pre-Gain, Sub-Bass-Shelf und parametrische EQ-Bänder.
5. `ui/controls/LookaheadLimiterPanel.kt`: Output-Drive, Ceiling, Lookahead und Release.
6. `ui/screens/PlayerScreen.kt`: Track-Anzeige mit Zeitcode, präzise Seekbar (für 2h-DJ-Sets optimiert), Datei-/Set-Auswahl (`OpenMultipleDocuments`), Platzhalter-Slot für Output-Meter aus P5 und griffige Transport-Sektion (`Prev`, `-30s`, `Play/Pause`, `+30s`, `Next`).
7. `ui/screens/RackScreen.kt`: `PresetBar`, Platzhalter-Slot oben für Live-Visualizer aus P5 und sauberer Sektions-Umschalter (`EQ` / `BAL` / `AGC` / `LIM`) – `EQ` und `LIM` sind sofort aktiv, `BAL` und `AGC` zeigen vorerst einen sauberen Platzhalter für P4b.
8. `ui/screens/AppRoot.kt`: 2-Tab-Navigation (`DECK` / `RACK`) + kompakte Mini-Player-Bar im `RACK`-Tab.
9. `ui/MainActivity.kt` (< 120 Zeilen): Edge-to-Edge, `GainBoyTheme`, Lifecycle-Hook (`ON_START`/`ON_STOP` -> `viewModel.setUiForeground(true/false)`) und `AppRoot`.
10. Aktualisiere `AGENTS.md`.

Gate: `./gradlew assembleDebug testDebugUnitTest` grün; App ist vollständig bedienbar und alltagstauglich für lokalen Set-Playback mit EQ & Limiter.

---

## Prompt P4b – Dynamik-Panels (`DynamicBalancerPanel` & `SidechainAgcPanel`)

Ergänze die beiden fehlenden DSP-Control-Panels im selben klaren GainBoy-Design und hänge sie in `RackScreen.kt` ein.

Aufgaben:
1. `ui/controls/DynamicBalancerPanel.kt`:
   - Modul-Bypass, 5-Band-Zielkurven-Regler (Sub, Low, Low-Mid, High-Mid, High), Strength, Attack/Release sowie klar beschriftete Regler für DJ-Break-Freeze und Band-Kill-Freeze.
2. `ui/controls/SidechainAgcPanel.kt`:
   - Modul-Bypass, Target-Loudness (LUFS/RMS), Sidechain-Highpass-Frequenz (Hz), Max-Boost (dB), Attack/Release und Silence-Freeze-Threshold.
3. Verbinde beide Panels in `ui/screens/RackScreen.kt` (ersetzt die Platzhalter aus P4a).
4. Prüfe, dass alle Parameter verzögerungsfrei hörbar greifen und in Presets gespeichert/geladen werden.
5. Aktualisiere `AGENTS.md`.

Gate: `./gradlew assembleDebug testDebugUnitTest` grün.

---

## Prompt P5 – Zero-Allocation Visualizers (`ui/visualizer/`)

Implementiere die hochfrequenten Echtzeit-Visualizer unter `io.github.mrlongnight.gainboy.ui.visualizer/` im cleanen, leicht Game-Boy-inspirierten Block-Segment-Look und binde sie in `PlayerScreen.kt` und `RackScreen.kt` ein.

KRITISCHE PERFORMANCE-REGELN:
- `meteringState` darf NICHT in `AppRoot`, `PlayerScreen` oder `RackScreen` als `.value` gelesen werden!
- Übergebe `meteringProvider: () -> DspMetering` direkt an die einzelnen Visualizer-Composables und lies den Wert erst innerhalb von `Canvas { ... }` bzw. `drawWithCache { ... }`.
- Alle `Path`, `Brush`, `TextPaint` und `FloatArray`-Puffer werden in `remember` / `drawWithCache` vorallokiert – NULL Objekt-Allokationen pro Frame!

Aufgaben:
1. `ui/visualizer/VisualizerUtils.kt`: Logarithmische Frequenz-zu-X-Abbildung (20 Hz – 20 kHz), dB-zu-Segment-Mapping (-72 dB bis 0 dB), vorallokierte Segment-Zeichenhelfer (Oliv `#9BBC0F` für Pegel, Amber `#E0A42B` / Magenta-Rot `#D1345B` für GR/Clipping).
2. `ui/visualizer/SpectrumVisualizer.kt`: Flüssiges 2048-FFT-Spektrum aus klaren Segment-Balken mit Peak-Hold-Decay und dezenter Sub-Bass-Markierung (`20–100 Hz`).
3. `ui/visualizer/DynamicBalancerMeter.kt`: 5-Band-Balkenanzeige (Boost/Cut aus der Mittellinie) + gut sichtbare `BREAK FREEZE` / `KILL HOLD` Status-Badges.
4. `ui/visualizer/OutputMeters.kt`: Stereo L/R Peak/RMS-Segment-Meter, Monospace Short-Term-LUFS & AGC-Gain-Anzeige sowie Limiter-GR-Balken (von rechts nach links).
5. Einbindung:
   - `RackScreen.kt`: Kompakter, einklappbarer Visualizer-Header mit Modus-Switch (`SPEC` / `5-BND` / `OUT`).
   - `PlayerScreen.kt`: Schlanke `OutputMeters`-Leiste im Deck-Header.
6. Aktualisiere `AGENTS.md`.

Gate: `./gradlew assembleDebug testDebugUnitTest` grün; Regler-Panels rekomponieren bei laufendem 60-FPS-Metering nicht; Metering stoppt bei App im Hintergrund (`ON_STOP`).

---

## Prompt P6 – Set-Analyzer (Stichproben-Scan), Release-Härtung & Final-Audit

Schließe GainBoy mit dem Hintergrund-Set-Analyzer, Release-Optimierung und einem vollständigen Architektur-Audit ab.

Aufgaben:
1. `dsp/SetAudioAnalyzer.kt` (< 250 Zeilen):
   - Schneller, coroutinen-abbrechbarer Stichproben-Analyzer (`Dispatchers.Default`), der für eine gewählte Audio-Datei (auch 2-Stunden-DJ-Sets) mehrere repräsentative Zeitfenster über `MediaExtractor`/`MediaCodec` decodiert (statt die komplette Datei linear durchzukauen).
   - Berechnet geschätzte Durchschnitts-Loudness (LUFS/RMS), Peak-Headroom und einen empfohlenen Input-Trim – plus saubere Fehlerbehandlung bei nicht unterstützten Formaten.
2. Integration in `PlayerViewModel.kt` und `PlayerScreen.kt` (Button „Set analysieren“ + dezenter Ergebnis-Chip mit 1-Tap „Trim anwenden“).
3. Release-Check:
   - `proguard-rules.pro` für `kotlinx.serialization` und Media3 verifizieren.
   - Sicherstellen, dass keine Debug-Logs im Release-Code bleiben.
4. Vollständiges Audit gegen `AGENTS.md` (als kurzen Abschlussbericht ausgeben):
   - Dateiliste aller `.kt`-Dateien inkl. Zeilenanzahl (keine Datei über 400 Zeilen).
   - Bestätigung: 0 Android-/Compose-Imports in `dsp/math/` & `dsp/stages/`.
   - Bestätigung: 0 Heap-Allokationen in `processBlock()` und `Canvas`-Draw-Blöcken.
   - `AGENTS.md` Routing Map vollständig aktuell.

Gate: `./gradlew assembleDebug assembleRelease testDebugUnitTest` komplett grün.


---

## Verifizierter Implementierungsstand – 29.11.2026, 08:44 MEZ

| Phase | Ergebnis |
|---|---|
| P0 | Erledigt – Fundament und Debug-Build erfolgreich |
| P1a | Erledigt – DSP-Basis und Pure-JVM-Tests erfolgreich |
| P1b | Erledigt – FFT, Dynamic Balancer, Sidechain-AGC und Pure-JVM-Tests erfolgreich |
| P2 | Implementierung und automatisierte Build-/Unit-Test-Gates erfolgreich; **manueller Hörtest auf echtem Gerät steht noch aus** |
| P3 | Erledigt – Persistenz, Serializer und Dual-State-ViewModel; Tests erfolgreich |
| P4a | Erledigt – Deck, Rack, Presets, EQ und Limiter; Build-/Unit-Test-Gate erfolgreich |
| P4b | Erledigt – Dynamic-Balancer- und AGC-Panels; Build-/Unit-Test-Gate erfolgreich |
| P5 | Erledigt – Spectrum-, 5-Band- und Output-Visualizer; Build-/Unit-Test-Gate erfolgreich |
| P6 | Implementierung, Release-Härtung und statischer Architektur-Audit erledigt; vollständiges CI-Gate erfolgreich |

**Letztes CI-Gate:** [Android CI – Run 46239090421](https://github.com/MrLongNight/GainBoy/actions/runs/46239090421), Commit `50c082e84ef8710189aedb35651b49b916a15e22`. Der Workflow führte `./gradlew assembleDebug assembleRelease testDebugUnitTest` aus; der Schritt endete erfolgreich.

### P6 – Audit-Ergebnis

- 51 Kotlin-Dateien geprüft; keine Datei über 300 Zeilen. Längste Datei: `ui/state/PlayerViewModel.kt`, 267 Zeilen.
- Keine Android-, Media3- oder Compose-Imports in `dsp/math/` oder `dsp/stages/`.
- Quelltextprüfung aller `processBlock()`-Implementierungen: keine expliziten Objekt-/Array-Allokationen, kein Boxing, keine allokierenden Collection-Operationen, Locks, Logs oder I/O im Audio-Callback.
- Set-Analyzer: Zwei-Stunden-Dateien werden mit fünf verteilten 8-Sekunden-Fenstern analysiert; bei fehlender Dauer-Metadaten wird sauber abgebrochen, statt versehentlich die gesamte Datei linear zu decodieren. Fensterplanung ist durch Pure-JVM-Tests abgesichert.
- Canvas-Draw-Blöcke verwenden vorgehaltene Meter-Snapshots, `remember`-Puffer und `TextPaint`; keine expliziten Heap-Puffer-Allokationen im Draw-Block.
- Release-Log-Suche nach `Log.d`, `Log.v`, `Log.i`, `println(`, `System.out` und `Timber.`: keine Treffer.
- Routing Map in `AGENTS.md` auf konkrete Dateien und Tests aktualisiert.
- Die Allokationsaussage ist ein statischer Source-Audit, keine Messung mit einem Runtime-Allocation-Profiler.

### Vollständige Kotlin-Dateiliste und Zeilenanzahl

| Datei | Zeilen |
|---|---:|
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferenceKeys.kt` | 10 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPreferencesRepository.kt` | 82 |
| `app/src/main/java/io/github/mrlongnight/gainboy/data/DspPresetSerializer.kt` | 27 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessor.kt` | 41 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt` | 82 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/PcmCodec.kt` | 13 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMath.kt` | 59 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisResult.kt` | 12 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/SetAudioAnalyzer.kt` | 146 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/BiquadFilter.kt` | 105 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/math/FftEngine.kt` | 144 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspMetering.kt` | 19 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspPresets.kt` | 16 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/model/DspSettings.kt` | 59 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DspStage.kt` | 11 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/DynamicBalancerStage.kt` | 130 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/LookaheadLimiterStage.kt` | 74 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/MeteringTapStage.kt` | 112 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/SidechainAgcStage.kt` | 70 |
| `app/src/main/java/io/github/mrlongnight/gainboy/dsp/stages/StaticEqStage.kt` | 80 |
| `app/src/main/java/io/github/mrlongnight/gainboy/service/DspEngineBridge.kt` | 20 |
| `app/src/main/java/io/github/mrlongnight/gainboy/service/PlaybackService.kt` | 33 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/MainActivity.kt` | 22 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/CommonControls.kt` | 48 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/DynamicBalancerPanel.kt` | 60 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/LookaheadLimiterPanel.kt` | 18 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/PresetBar.kt` | 49 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/SidechainAgcPanel.kt` | 45 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/controls/StaticEqPanel.kt` | 31 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/AppRoot.kt` | 48 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/PlayerScreen.kt` | 67 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/screens/RackScreen.kt` | 65 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerUiState.kt` | 31 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt` | 267 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Color.kt` | 7 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Theme.kt` | 12 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/theme/Type.kt` | 15 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/DynamicBalancerMeter.kt` | 100 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/OutputMeters.kt` | 100 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/SpectrumVisualizer.kt` | 60 |
| `app/src/main/java/io/github/mrlongnight/gainboy/ui/visualizer/VisualizerUtils.kt` | 81 |
| `app/src/test/java/io/github/mrlongnight/gainboy/data/DspPresetSerializerTest.kt` | 66 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/BiquadFilterTest.kt` | 35 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/CustomDspAudioProcessorTest.kt` | 63 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DspChainTest.kt` | 43 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/DynamicBalancerStageTest.kt` | 80 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/FftEngineTest.kt` | 27 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/LookaheadLimiterStageTest.kt` | 25 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SetAnalysisMathTest.kt` | 62 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/SidechainAgcStageTest.kt` | 31 |
| `app/src/test/java/io/github/mrlongnight/gainboy/dsp/StaticEqStageTest.kt` | 25 |

**Verbleibender manueller Schritt:** P2-Hörtest auf einem echten Android-Gerät (Background-Playback, Seeking ohne Knacksen, Kopfhörer-Abziehen pausiert, Gain/Limiter hörbar sauber). Erst nach diesem Test ist auch das ursprüngliche P2-Gesamt-Gate vollständig erfüllt.
