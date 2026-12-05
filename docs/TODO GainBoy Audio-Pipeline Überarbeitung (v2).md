# TODO: GainBoy Audio-Pipeline Überarbeitung (v2)

*Revidierte Fassung für einen Coding Agent ohne Codeausführung (nur CI) · Basis: Commit 8893e2c (main) · Stand 04.12.2026*

GainBoy macht genau eine Sache: automatische Pegelvereinheitlichung über Set-Analyse. Alles, was das nicht direkt unterstützt, wird entfernt. Waveform, Level Meter, System Boost und Limiter bleiben. Solange dieses Dokument offen ist, hat es Vorrang vor den Invarianten in `AGENTS.md` zu Master-Bypass, Advanced-DSP und DSP-Reihenfolge (siehe 0.1).

**✋ = nur der Nutzer kann das (Gerät/Messung).** Alles andere erledigt der Agent. Phasen in Reihenfolge abarbeiten. CI wird pro Commit nachgeführt; auf Ergebnisse wird nicht gewartet. Eine Phase gilt erst als abgeschlossen, wenn für ihren letzten maßgeblichen Commit Debug, Release, Tests und Lint erfolgreich sind.

## A. Arbeitsregeln für CI-only

1. **Kleine Commits, direkt weiterarbeiten.** Jeder Commit löst einen CI-Lauf für seinen SHA aus. Nach dem Push weder warten noch pollen; unmittelbar mit dem nächsten eindeutig spezifizierten Task fortfahren. Frühere CI-Läufe werden bei jedem folgenden Commit einmalig geprüft. Der Workflow verwendet SHA-spezifische Concurrency-Gruppen und `cancel-in-progress: false`, damit Folge-Commits vorherige Läufe nicht abbrechen.
2. **Referenzen vor dem Löschen.** Vor jedem Löschen/Umbenennen Symbol und Dateiname in `app/src/main`, `app/src/test`, `docs/` und `AGENTS.md` suchen. Reihenfolge: Aufrufer → Definition → Tests → Routing Map. Alles im selben Commit.
3. **Audit-Tests sind String-Greps über den Quelltext** (`GainBoyArchitectureAuditTest`, `PlayerUiArchitectureAuditTest`, `SetAnalysisArchitectureAuditTest`; außerdem `ReleaseArchitectureAuditTest` und `StereoRmsEventArchitectureTest` — vor Berührung von Release-Config bzw. `StereoRmsEvents` lesen). Vor jeder Änderung die Assertions lesen, die die Datei erwähnen, und im selben Commit auf den neuen Sollzustand umschreiben. Nicht abschwächen; löschen nur, wenn das Feature entfällt.
4. **Zeilenlimits.** Jede `.kt` (auch Tests) < 400 Zeilen. `CustomDspAudioProcessor.kt` und `SetAudioAnalyzer.kt` < 250 (Ziel ≤ 220). Neue Logik immer in neue Dateien. Nach dem Schreiben die Datei neu lesen und Zeilen zählen.
5. **Routing Map.** Jede neue/gelöschte/verschobene `.kt` (inkl. Tests) im selben Commit in `docs/SOURCE_ROUTING_MAP.md` eintragen bzw. entfernen.
6. **Echtzeit-Pfad.** In `processBlock()` und allem, was es aufruft: kein Logging, keine Allokation, keine Locks, kein I/O. Logging nur außerhalb des Audio-Threads.
7. **Canvas-Draw.** Keine Allokationen (`FloatArray(`, `Paint(`, `listOf`, `.map`). Text über vorallokierte `CharArray` wie `writeMeterValue()` in `OutputMeters.kt`, kein `String.format` im Draw.
8. **Persistenz.** Neue Felder mit Default; JSON bleibt tolerant (`ignoreUnknownKeys` ist bereits aktiv). DataStore nie destruktiv; der Room-Cache darf (`fallbackToDestructiveMigration`).
9. **CI sieht nicht:** Compose-Laufzeitfehler (z. B. `LazyColumn` in `verticalScroll` stürzt zur Laufzeit ab), MediaCodec-Verhalten, FileProvider-Konfiguration, WorkManager, Hörbares. Dafür gibt es ✋-Checkpoints. Nichts als „verifiziert“ melden, was nur CI-grün ist.
10. **Docs im selben Commit** wie die Code-Änderung. Geräte-Checkboxen in `docs/DEVICE_VALIDATION.md` hakt nur der Nutzer ab.
11. Keine Audiodateien oder andere Binärdateien ins Repo.


### CI-Laufstatus

Nur offene CI-Läufe und noch nicht verifizierte Fehlerursachen führen. Höchstens drei Zeilen dürfen den Status `QUEUED`, `IN_PROGRESS` oder `FAILURE` haben.

| Commit | CI-Run | Status | Befund / nächster Fix |
|---|---|---|---|
| `6efc2ce` | [#519](https://github.com/MrLongNight/GainBoy/actions/runs/47483731500) | `FAILURE` | Zwischenstand: PCM-Converter war bereits eine Instanz, der Decode-Loop rief noch die alte statische API auf. In den Folge-Commits verdrahtet; endgültige Verifikation steht aus. |
| `7712d60` | [#521](https://github.com/MrLongNight/GainBoy/actions/runs/47483772089) | `IN_PROGRESS` | Korrigiert beide Decoder-Ausgabepfade auf dieselbe wiederverwendete Converter-Instanz. |
| `1008641` | [#523](https://github.com/MrLongNight/GainBoy/actions/runs/47483855644) | `QUEUED` | Dokumentiert Messlauf 1 und den nachgewiesenen PCM-Akkumulationsanteil von 50,85 %. |

#506–#508 waren Fehler auf älteren Commits vor dem Logger-Fix; #509 und der Main-Merge #510 haben diesen Fix mit `SUCCESS` bestätigt. Aktueller Performance-Commit: `1b3f77b`.

**Pflege-Regeln:**
- Direkt nach einem Commit den zugehörigen Run in diese Tabelle aufnehmen, sobald GitHub eine Run-ID liefert. Danach sofort weiterarbeiten.
- Bei jedem weiteren Commit die Status aller in dieser Tabelle geführten Runs einmal abrufen und die Tabelle aktualisieren. Nicht pollen und nicht auf aktive Läufe warten.
- Bei `FAILURE` den fehlgeschlagenen Job-Log lesen, die konkrete Ursache beheben und den Fix im unmittelbar nächsten passenden Commit aufnehmen. Audit-Tests niemals abschwächen, nur um CI grün zu bekommen.
- Einen Fehler erst aus der offenen Tabelle entfernen, wenn ein nachfolgender CI-Lauf die Korrektur erfolgreich bestätigt. Den Fix-Commit beim Schließen in der Commit-Beschreibung oder im Task-Verlauf festhalten.
- Abgeschlossene erfolgreiche oder durch einen verifizierten Fix abgelöste Läufe aus dieser Tabelle entfernen. Nie mehr als drei offene/aktive/fehlerhafte Läufe gleichzeitig in der Tabelle führen.

## B. Entscheidungen (Default, bis der Nutzer widerspricht)

- **E1 Pre-Gain:** Konstante −6 dB (`GainPolicy.PRE_GAIN_DB`), wirkt für nicht analysierte Sets. Der Track-Trim wird **relativ zum Pre-Gain** berechnet, sodass Pre-Gain + Trim = Gesamtgain zum Ziel. Ohne das landen alle Sets 6 dB unter `targetLufs`.
- **E2 Analyse-Auslösung** bleibt wie im Code: Batch beim App-Start und „Alle Sets neu analysieren“. Wiedergabe startet nie eine Analyse (Audit-Tests erzwingen das). Nicht analysiert → nur Pre-Gain.
- **E3 Limiter-Panel:** Nur Ceiling, Lookahead und Release bleiben bedienbar. Drive und Makeup werden fest 0 (sie verschieben die Lautheit an der Analyse vorbei).
- **E4 Peak-Regel** (`min(Lautheits-Gain, Peak-Gain)`) bleibt vorerst. Die aktive Grenze (LOUDNESS / PEAK / CLAMP) wird geloggt und angezeigt. Algorithmusänderungen erst nach Messdaten (Phase 7).
- **E5 Meter:** Standardtheme ist RETRO\_GBC (`RetroMetering`), das moderne Theme nutzt `OutputMeters`. Beide müssen dieselben Neuerungen zeigen; Gemeinsames in `OutputMeterTelemetry`.
- **E6 Akku-Link** wird entfernt. Bricht die Analyse auf dem Nubia im Hintergrund ab, wieder einführen.
- **E7 System Boost** bleibt unverändert; nur der Text wird angepasst (wirkt nur mit Kopfhörern und nur, wenn GainBoy nicht spielt).

## Phase 0 — Basis schaffen

- [x] **0.1 AGENTS.md + Scope:** Abschnitt „Aktiver Umbau“ ergänzen: verweist auf dieses Dokument und nennt die Vorrangregel (Master-Bypass-, Advanced-DSP- und DSP-Reihenfolge-Invarianten gelten nicht mehr; Neufassung in Phase 8). `docs/SCOPE.md` anlegen: „GainBoy normalisiert die Lautstärke unterschiedlich lauter DJ-Sets automatisch auf ein einheitliches Ziel-Niveau. Bei Abweichungen wird der Algorithmus korrigiert, nicht der Nutzer.“ plus Entscheidungen E1–E7.
- [x] **0.2 CI-Signal verbessern** (eigener Commit): In `.github/workflows/android.yml` den Lint-Schritt mit `if: ${{ !cancelled() }}` versehen (er läuft sonst nicht, wenn Tests fehlschlagen). In `app/build.gradle.kts` Testfehler mit voller Meldung ins Log schreiben (`testOptions.unitTests.all { it.testLogging { events("failed"); exceptionFormat = FULL } }`), damit die Audit-Meldungen im CI-Log stehen. Strings, die `GainBoyArchitectureAuditTest` in der Gradle-Datei prüft, nicht verändern.
- [x] **0.3 Grüne Baseline:** `PlayerUiArchitectureAuditTest.kt` hat 408 Zeilen. Die vier Settings-Tests (`playerAndSettingsAreTheOnlyDestinations…`, `settingsKeepAutoLevel…`, `settingsDynamicsExpose…`, `experimentalDspControls…`) in neue `PlayerUiSettingsAuditTest.kt` verschieben (eigene private Helfer `source()`/`projectRoot()`), Routing Map ergänzen. Sonst nichts ändern. CI bestätigt die Baseline über die CI-Laufstatus-Tabelle; die weitere Task-Arbeit wird nicht bis zum Ergebnis angehalten.


**Stand 1.2:** Vollständige Analyse-Diagnostik wird am Laufzeitergebnis mitgeführt und in beiden WorkManager-Analysepfaden außerhalb des Audio-Threads in `PipelineLog` geschrieben. Die Room-Persistenz bleibt unverändert.

## Phase 1 — Logging und Messinstrumentierung

Zuerst, damit Messdaten früh entstehen und der Nutzer parallel zum Aufräumen messen kann.

- [x] **1.1 `PipelineLog`** (neu in `data/`, nie im Audio-Thread): ein einzelner Hintergrund-Writer. Rotation: zwei Dateien à max. 512 KB. Kopfzeile mit `BuildConfig.VERSION_NAME`/`VERSION_CODE`, Gerät, Android-Version. Reine Format-/Rotationslogik in eigener, testbarer Klasse.
- [x] **1.2 Analyse-Log pro Set und Lebenszyklus:** Vollständige Decoder-Diagnostik plus Beginn, Erfolg, Fehler, Abbruch und Skip-Grund. Auch ohne optionale `SetAnalysisResult.diagnostics` werden die verfügbaren Ergebniswerte protokolliert. Fehler enthalten Fehlerklasse, Cause-Chain und begrenzten Stack-Ausschnitt. Batch-Start/Ende, Preferences, Bibliotheks-Scan, Fingerprint-/Cache-Lookups, Skip-Gründe und Persistenzfehler werden phasenbezogen erfasst. URI-Werte nur als Schema plus Hash. Zeit pro Puffer messen, nie pro Sample. Neue Logik in neue Dateien (Analyzer-Limit!).
- [x] **1.3 Wiedergabe-Log:** Ereignisse bei Trackwechsel (URI-Hash, analysiert ja/nein) und Trim-Änderung (Ziel-Trim, Pre-Gain, Grenze); 1-Hz-Sample der Limiter-Reduktion (Maximum seit dem letzten Sample), nur während der Wiedergabe. Gesampelt im ViewModel-Polling, nicht im Audio-Thread. Ist Metering im Hintergrund inaktiv, nur Ereignisse loggen.
- [x] **1.4 Export und Zwischenablage:** Button „LOGFILE EXPORTIEREN“ im SYSTEM-Tab über `FileProvider` und `ACTION_SEND` mit `FLAG_GRANT_READ_URI_PERMISSION`; zusätzlich „NUR LOG-INHALT KOPIEREN“ zum direkten Kopieren der chronologisch aneinandergehängten Logdatei-Inhalte ohne Dateinamen/Trenner. Export-/Kopier-Anforderungen und Fehler werden ebenfalls protokolliert. Kein Log-Text im Intent (Binder-Limit).
- [x] **1.5 Tests:** Rotation, Formatierung, chronologische Zusammenführung, Exception-Kontext und getrennte Clipboard-Aktion als JVM-/Architekturtests.

* **✋ Messlauf 1:** Debug-APK aus dem CI-Artefakt installieren, ein langes Set (idealerweise 2 h) und ein kurzes Set per „ALLE SETS NEU ANALYSIEREN“ analysieren, Log exportieren und als `docs/measurements/messlauf-1.txt` ins Repo legen (oder dem Agent geben). Dabei prüfen, ob der Export-Button das Share-Sheet öffnet.

## Phase 2 — Analyzer-Performance (datengetrieben)

Vorheriger Quellcode-Befund: Der Decode-Loop wartete pro Durchlauf bis zu 2 × 10 ms (Input- und Output-Dequeue) und verarbeitete höchstens einen Puffer je Seite. Außerdem löste der Fortschritts-Callback pro Sekunde Audiozeit einen WorkManager-Schreibvorgang aus. Die fest spezifizierten Wartezeit- und Progress-Engpässe sind in den Tasks 2.2 und 2.3 adressiert; die Rechenanteile 2.4/2.5/2.6 bleiben bis zu tatsächlichen Diagnosedaten konditional.

- [x] **2.1 Auswertung Messlauf 1:** `docs/ANALYSIS.md` dokumentiert die Gerätedaten. Die PCM-Akkumulation beträgt 304.047 ms bzw. 50,85 % der 597.957 ms Wallzeit. Die Prozess-CPU-Zeit ist wegen möglicher paralleler App-Arbeit nicht isoliert interpretierbar.
- [x] **2.2 A – Decode-Loop:** `SetAnalyzerDecodeLoop.kt` drainiert Input- und Output-Puffer in non-blocking Schleifen mit Timeout 0. Nur wenn eine vollständige Runde nichts bewegt hat, wird genau eine Seite bis maximal 10 ms blockierend abgefragt; Input/Output-Warte-Seite wechselt. Der Idle-Abbruch basiert auf 5 Sekunden Wallzeit. `SetAudioAnalyzer.kt` ist Orchestrator mit 115 Zeilen (Ziel ≤ 200).
- [x] **2.3 B – Fortschritt drosseln:** Beide WorkManager-Analysepfade schreiben Progress nur bei geänderter Prozentzahl und mindestens 500 ms monotoner Wallzeit seit dem letzten asynchronen Update.
- [ ] **2.4 C – Block-Verarbeitung:** Messlauf 1 überschreitet mit 50,85 % die >25-%-Schwelle. Umsetzung in PR #32: `LoudnessAccumulator.addInterleaved(samples, count)`, wiederverwendeter Float-Puffer und JVM-Tests für Ergebnisgleichheit. CI-Verifikation und Messlauf 2 stehen noch aus.
- [ ] **2.5 D – Datenquelle**, falls der Extractor-Read-Anteil groß ist: `ContentResolver.openFileDescriptor(uri, "r")` statt `setDataSource(context, uri, null)`.
- [ ] **2.6 E – Async-`MediaCodec`** nur, wenn A–D nicht reichen. Kein Selbstzweck.
- [x] **2.7 JVM-Tests** (`LoudnessAccumulatorGateTest.kt`, synthetische Signale):
  - Stereo, 997 Hz, −23 dBFS Spitze auf beiden Kanälen → −23,0 LUFS (±0,1).
  - 40 s bei −20 dBFS + 20 s bei −45 dBFS (> 10 LU leiser) → ≈ −20,0 LUFS (leiser Teil vom relativen Gate verworfen).
  - 40 s bei −20 dBFS + 20 s bei −26 dBFS → ≈ −21,25 LUFS (±0,15; beide Teile über dem Gate).
  - Stille → `integratedLufs == null`.
  - Mono entspricht Stereo mit identischen Kanälen (Dual-Mono). ffmpeg `ebur128` kann für Mono-Dateien 3 LU niedriger ausweisen; siehe `docs/ANALYSIS.md`.
  - Echte Dateien (MP3/AAC/FLAC/WAV) bleiben Android-/Gerätetests; ein Referenzvergleich mit ffmpeg ist eine separate Geräte-/Dateiprüfung.

* **Ziel:** ≥ 20× Echtzeit (2-h-Set ≤ 6 min); Untergrenze der alten Planung: 8× (2 h ≤ 15 min). Eine echte Geschwindigkeitsmessung wird durch CI/JVM-Tests nicht behauptet.
* **✋ Messlauf 1** für reale CPU-/Wallzeit und Decoder-Anteile bleibt offen; **✋ Messlauf 2** nach den Maßnahmen dient dem direkten Vorher/Nachher-Vergleich.

## Phase 3 — Aufräumen (vier Commits, jeder CI-grün)

Pro Commit gelten die Regeln A2, A3 und A5.

- [ ] **3.A Kalibrierung und Akku-Link:** Löschen: `CalibrationController.kt`, `CalibrationToneFile.kt`, `CalibrationTonePlan.kt`, `CalibrationTonePlanTest.kt`. Bereinigen: `PlayerViewModel` (`playCalibrationTone`, `stopCalibrationTone`, `finishCalibrationSession`, `calibrationToneUri`, `isCalibrationTrack`, Frühausstieg in `onMediaItemTransition`, Cache-Datei-Löschung in `onCleared`), `PlayerUiState`/`PlayerUiStateMapper` (`isCalibrationToneActive`), `SettingsScreen` (Testton-Block, Akku-Button samt unbenutzten Imports). Audit: `calibrationBuildsNineReferenceTones…` löschen; Assertions zu „TESTTON“ in `PlayerUiSettingsAuditTest` entfernen.
- [ ] **3.B Presets und Master-Bypass:** Löschen: `DspPresets.kt`, `PresetBar.kt`. Bereinigen: ViewModel (`selectPreset`, `saveCustomPreset`, `deleteCustomPreset`, `customPresets`), `PlayerUiState` (`factoryPresets`, `customPresets`), `DspPreferencesRepository`/`DspPreferenceKeys`/`DspPresetSerializer` (Preset-Funktionen), `DspPresetSerializerTest`; `masterBypass` aus `DspSettings`, `DspChain` (inkl. `lookaheadLatencyUs`) und Tests (`DspChainTest`; `CustomDspAudioProcessorTest` und `DspEngineBridgeTest` auf Verweise prüfen). Achtung: `persistedDspSettingsOnlyInitialize…` verlangt ≥ 6 × `distinctUntilChanged()` im Repository — fällt ein Flow weg, die Zahl anpassen.
- [ ] **3.C Advanced-DSP:** Löschen: `StaticEqStage`, `DynamicBalancerStage`, `SidechainAgcStage`, ihre Tests, `StaticEqPanel`, `DynamicBalancerPanel`, `SidechainAgcPanel`, `ui/visualizer/DynamicBalancerMeter.kt`. Bereinigen: `DspChain` (alle Advanced-Teile, `advancedDspEnabled`), `DspSettings` (`advancedDspEnabled`, `StaticEqSettings`, `DynamicBalancerSettings`, `SidechainAgcSettings`, `EqBand`), `DspMetering`/`DspMeteringSnapshot`/`MeteringTapStage` (Balancer-Telemetrie) samt `MeteringTapStageTest`, `LiveVisualizerHeader`, `SettingsScreen` (Advanced-Block; `DspModuleCard` nur löschen, wenn danach unbenutzt). `BiquadFilter`/`FftEngine` nur löschen, wenn nach Referenzsuche unbenutzt (FFT speist das Spektrum). Audit: `advancedDspStagesRequireExplicitOptIn…` ersetzen durch „DspChain enthält keine Advanced-Stages und endet mit dem Limiter“; `meteringIsReadOnlyInsideVisualizerDraw…` ohne `DynamicBalancerMeter.kt`; `experimentalDspControls…` und `settingsDynamics…` löschen.
- [ ] **3.D AutoLevel-Reste:** `AutoLevelSettings` und das Feld `autoLevel` entfernen. `DspPresetSerializer` ist bereits tolerant (`ignoreUnknownKeys`, `encodeDefaults`, `coerceInputValues`) — dort nichts umbauen. Neuer Test: alter JSON-String mit `masterBypass`, `advancedDspEnabled`, `autoLevel`, `staticEq` … dekodiert fehlerfrei, `targetLufs` und `limiter` bleiben erhalten.

* **✋ Kurzcheck** nach 3.D: App startet, Settings öffnen, Musik spielt.

## Phase 4 — Schlanke Pipeline und Gain-Mathematik

Ziel: Input → Pre-Gain → Track-Trim → Limiter → Metering-Tap.

- [ ] **4.1 `GainPolicy`** (neu, `dsp/model/`, reines JVM): `PRE_GAIN_DB = -6f`, `MIN_TOTAL_GAIN_DB = -12f`, `MAX_TOTAL_GAIN_DB = 18f`; Trim-Bereich = Gesamtbereich − Pre-Gain. Die heute an vier Stellen duplizierten Klemmwerte (`SetAnalysisMath`, `AutomaticTrimState`, `freezeForHandoff`, `DspChain`) darauf umstellen.
- [ ] **4.2 Trim relativ zum Pre-Gain:** `SetAnalysisMath.calculateStaticTrimDb(..., preGainDb: Float = 0f)` — Name und Default erhalten, sonst brechen Tests und Audit-Strings. `AutomaticTrimState.applyAnalysis` übergibt `GainPolicy.PRE_GAIN_DB`. Die aktive Grenze (LOUDNESS/PEAK/CLAMP) über eine zweite Funktion liefern, ohne die bestehende Signatur zu ändern. Tests in `SetAnalysisMathTest`: bei Pre-Gain −6 und Ziel −8, Set −14 LUFS, Peak −6 dBFS → Gesamtgain +6, Trim +12; Set mit Peak 0 dBFS → durch Peak begrenzt.
- [ ] **4.3 `DspChain` auf drei Stufen:** Pre-Gain und Trim als kombinierte Rampe (besteht bereits), `outputTrimDb` entfernen, Limiter. In `configure()` den Pre-Gain-Zustand auf den Zielwert initialisieren statt auf 1,0 (sonst startet jedes Set nach Formatwechsel kurz zu laut). `AUTOMATIC_TRIM_SMOOTHING_SECONDS` von 0,3 auf 0,6 s erhöhen (≈ 99 % nach 2,8 s): Das ist der gewünschte Soft-Fade, er existiert bereits und muss nicht neu gebaut werden. `DspChainTest` anpassen.
- [ ] **4.4 `DspSettings`:** `preGainDb`, `outputTrimDb` entfernen. **Verschachteltes `limiter`-Objekt und bestehende Feldnamen behalten** (nicht flachziehen, sonst gehen gespeicherte Limiter-Werte verloren). In `freezeForHandoff` `limiter.driveDb` und `makeupDb` auf 0 erzwingen (E3) und `automaticTrimDb` auf den Trim-Bereich klemmen. Drive-/Makeup-Regler aus `LookaheadLimiterPanel` entfernen.
- [ ] **4.5 Metering-Umbenennung:** `agcGainDb` → `trimGainDb`. Veröffentlicht wird der **tatsächlich angewendete (geglättete)** Trim in dB statt des Ziels `automaticTrimDb`. Betroffen: `DspMetering`, `DspMeteringSnapshot`, `EmptyDspMetering`, `MeteringTapStage`, `DspChain`, `OutputMeterTelemetry`, `DspChainTest` (der Test, der `agcGainDb == automaticTrimDb` fordert) und die Audit-Strings `agcGainDb`/`"AGC"` in `PlayerUiArchitectureAuditTest`.
- [ ] **4.6 Audit-Strings in `PlayerViewModel` unverändert lassen:** `applyAutomaticAnalysisTrim`, `automaticTrimState.applyAnalysis(trackUri, result, _uiState.value.dspSettings)`, `settings.copy(automaticTrimDb = automaticTrimState.trimDb)`, `resetForTrack`. Die Mathematik ändert sich unterhalb dieser Aufrufe.

* **✋ Hörtest:** zwei Sets mit deutlich unterschiedlicher Lautheit; gleicher Eindruck? Fade beim Start hörbar, aber unauffällig?

## Phase 5 — Level Meter und Spektrum

- [ ] **5.1 Original-Pegel:** `DspMetering` liefert `inputPeakL/R` und `inputRmsL/R` bereits (vor Pre-Gain gemessen, `captureInput`). Kein neuer Messpunkt in `CustomDspAudioProcessor` nötig; die Datei bleibt unangetastet. `StereoRmsFrame` enthält nur den Output; den Original-Pegel im Canvas über `meteringProvider()` lesen (vom Audit verlangt).
- [ ] **5.2 Dual-Anzeige** in `OutputMeters` und `RetroMetering` (gemeinsame Zeichenhilfe in neuer Datei in `ui/visualizer/`): Output wie bisher als RMS-Segmente, Original als schmale Markierung oder zweite dünne Leiste je Kanal.
- [ ] **5.3 Gain-Anzeige** als eigene Leiste unter dem Pegel (Skala −12…+18 dB, 0 dB markiert), nicht als Umfärbung der Pegelsegmente (deren Farben bedeuten SAFE/WARNING/CLIPPING). Modus A: Gesamtgain in einer Farbe. Modus B: Pre-Gain und Trim getrennt.
- [ ] **5.4 Minidisplays** in `OutputMeterTelemetry` (von beiden Themes genutzt): Pre-Gain, Trim, Gesamt, jeweils dB und %. % = 10^(dB/20) × 100. Text per `CharArray`-Writer; Gesamt = `PRE_GAIN_DB` + `trimGainDb`. Aus „AGC“ wird „TRIM“.
- [ ] **5.5 Spektrum und Toggles:** Heute liegt `LiveVisualizerHeader` (Spektrum + Meter) im ANALYSE-Tab der Settings, die Pegelanzeige zusätzlich im Player. Ziel: Level Meter und Spektrum im Player-Deck, Spektrum unter dem Meter; Visualizer aus den Settings entfernen. Neue Felder in `UiAppearanceSettings` (Defaults: alles an, Modus A): `showLevelMeter`, `showSpectrum`, `showPreGain`, `showTrim`, `showTotalGain`, `gainDisplayMode`. Setter in `UiAppearanceController`, Schalter im DESIGN-Tab (`AppearanceSettingsPanel`), `UiAppearanceSettingsTest` erweitern. Audit-Assertion `LiveVisualizerHeader(viewModel)` in Settings anpassen.

* **✋ Sichtcheck** in beiden Themes (RETRO\_GBC und modern): Original-/Output-Pegel, Gain-Leiste, Minidisplays, Toggles.

## Phase 6 — Erklärtexte und Analyse-Tab

- [ ] **6.1 Audio-Tab-Texte** (gegenüber der alten Fassung korrigiert):
  - `targetLufs`: „Ziel-Lautheit. Der Trim jedes bereits analysierten Sets wird sofort daraus neu berechnet; die Analyse selbst bleibt unverändert.“ (Der Regler wirkt also sofort, nicht erst nach einer Analyse.)
  - `allowedLimiterGrDb`: „Wie stark der Limiter ein Set beim Anheben dauerhaft begrenzen darf. 0 = nie. Bei Sets mit hohen Spitzen bestimmt dieser Wert, wie weit sie angehoben werden.“
  - Limiter-Panel (nur Ceiling/Lookahead/Release): Ceiling geht in die Trim-Berechnung ein; Lookahead und Release wirken live.
- [ ] **6.2 System-Tab:** System Boost: „Zusätzlicher Verstärker für andere Apps, nur mit angeschlossenem Kopfhörer. Pausiert, solange GainBoy spielt. Experimentell, nicht jedes Gerät unterstützt ihn.“ Logfile-Export hier.
- [ ] **6.3 Kontexttexte** in den Minidisplays: Pre-Gain = fester Startwert für nicht analysierte Sets (Headroom). Trim = pro Set berechnet, sodass Pre-Gain + Trim das Ziel erreicht, soweit Peak- und Limiter-Budget es erlauben.
- [ ] **6.4 Analyse-Tab:** Status-Text, „Alle Sets neu analysieren“ und „Abbrechen“ bleiben. Neue schreibgeschützte Liste je Set: integrated LUFS, Peak, Trim, aktive Grenze (Lautheit/Peak), Dauer, Status. Dafür neue DAO-Abfrage `getAllLoudness()` plus kleiner Controller. **Keine `LazyColumn`:** die Settings liegen in einer `verticalScroll`-Column, das stürzt zur Laufzeit ab. Normale `Column`, höchstens 50 Zeilen sichtbar, dazu „Mehr anzeigen“.

* **✋ Sichtcheck** Analyse-Tab und Log-Export.

## Phase 7 — Algorithmus-Spezifikation und Gate-Validierung

- [ ] **7.1 `docs/ANALYSIS.md`:** Ist-Stand dokumentieren: BS.1770-4 K-Filter, 400-ms-Blöcke mit 100 ms Hop, absolutes Gate −70 LUFS, relatives Gate −10 LU, Histogramm mit 0,1-LU-Bins, Mono als Dual-Mono, mehr als 2 Kanäle nicht analysierbar, Trim-Formel inklusive Peak-Regel (nur Sample-Peak, kein True Peak), Verhalten bei Intro/Break/Outro (leise Blöcke verwirft das relative Gate).
- [ ] **7.2 Datenbasis ✋:** mindestens 5 Sets analysieren (typisch laut, langes Ambient-Intro, langer Break, sehr laut/geclippt, leise). Die Logs liefern LUFS für −10 LU, −15 LU und ohne relatives Gate sowie den verworfenen Blockanteil.
- [ ] **7.3 Entscheidungsregel:** Standard (−10 LU) beibehalten, solange |LUFS(−10) − LUFS(−15)| ≤ 1,5 LU. Bei größerer Abweichung das Set nach Gehör vergleichen (✋) und die Entscheidung begründet in `docs/ANALYSIS.md` festhalten. Ebenso auswerten, wie oft die Peak-Grenze statt der Lautheit den Trim bestimmt. Ist das häufig, ist das Ziel-Niveau mit dem aktuellen Limiter-Budget nicht für alle Sets erreichbar → Entscheidung E4 überprüfen.
- [ ] **7.4 Falls der Algorithmus geändert wird:** Room-`version` erhöhen (Cache ist regenerierbar, `fallbackToDestructiveMigration` ist aktiv) und die Audit-Assertion `version = 3` anpassen. Danach analysiert der App-Start automatisch neu.
- [ ] **7.5 Verhalten ohne Analyse** in `docs/ANALYSIS.md` festschreiben: neues Set → Pre-Gain; Analyse nur über Batch (E2); Trim vorhanden → Fade über ca. 3 s (4.3); Analyse fehlgeschlagen → Wiedergabe mit Pre-Gain, Log-Eintrag.

## Phase 8 — Abschluss, Docs, CI

- [ ] **8.1 `AGENTS.md` neu fassen:** Master-Bypass-Invariante, Advanced-Opt-in und alte DSP-Reihenfolge entfernen. Neu: Reihenfolge Pre-Gain + Trim → Limiter → Metering-Tap, `GainPolicy`, Logging nie im Audio-Thread, Verweis auf `docs/ANALYSIS.md` und `docs/SCOPE.md`. Abschnitt „Aktiver Umbau“ entfernen.
- [ ] **8.2 `README.md`, `docs/ARCHITECTURE.md`, `docs/SOURCE_ROUTING_MAP.md`** angleichen (gelöschte und neue Dateien).
- [ ] **8.3 `docs/DEVICE_VALIDATION.md`:** Abschnitte „Erweiterter DSP“ und „Kalibrierung“ streichen. Pflichtteil ergänzen um „Zwei Sets, gleiche Lautheit“, „Fade am Setstart“, „Limiter ohne Pumpen/Clipping“, „Log-Export“. Setup bleibt: Nubia mit kabelgebundenen JBL-In-Ears.
- [ ] **8.4 `TODO.md`:** Erledigtes entfernen, Offenes (Gerätetest, Dependency-Updates) belassen. Dieses Dokument löschen, wenn alles erledigt ist.
- [ ] **8.5 Vollständige CI** für den letzten `main`-SHA: Debug, Release, Tests, Lint, alles SUCCESS.

## Phase 9 — ✋ Gerätetest (nur Nutzer)

- [ ] Nubia + JBL-In-Ears, Checkliste aus `docs/DEVICE_VALIDATION.md`.
- [ ] Zwei unterschiedlich laute Sets: Analyse abwarten, abspielen. Gleiche wahrgenommene Lautstärke?
- [ ] Fade beim Wechsel von „nur Pre-Gain“ zu „Pre-Gain + Trim“ hörbar, aber nicht störend?
- [ ] Limiter greift nicht hörbar ein (kein Pumpen, kein Clipping); das Log zeigt die Limiter-Reduktion.
- [ ] Ergebnis (PASS/FAIL, Commit, Android-Version) in `docs/DEVICE_VALIDATION.md` eintragen.

## Nicht im Scope

System-Boost-Logik, Waveform (`AudioWaveformRepository`, Waveform-Composable), Dependency-Updates (siehe `TODO.md`).
