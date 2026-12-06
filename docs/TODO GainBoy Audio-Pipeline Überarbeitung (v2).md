# GainBoy – Audio-Pipeline: offene Arbeit

GainBoy normalisiert unterschiedlich laute DJ-Sets anhand vollständiger Set-Analysen. Bei Abweichungen wird der Algorithmus korrigiert, nicht der Nutzer. Dieses Dokument enthält nur aktuelle Regeln, Entscheidungen und offene Aufgaben.

**✋ = Geräteprüfung/Messung durch den Nutzer.** CI-Erfolg ersetzt keine Laufzeit- oder Hörprüfung.

## Arbeitsregeln

1. Kleine, unabhängige Commits direkt auf `main`; nach jedem Commit den nächsten unabhängigen Task beginnen, nicht auf CI warten.
2. CI-Status nur in der Tabelle unten führen. Offene Runs beim nächsten Commit einmal prüfen; Fehler bis zur erfolgreichen Korrektur offen halten. Höchstens drei offene Einträge.
3. Vor Löschen/Umbenennen Aufrufer, Definitionen, Tests, Audit-Assertions und `docs/SOURCE_ROUTING_MAP.md` prüfen; Änderungen gemeinsam committen.
4. Kotlin-Dateien < 400 Zeilen; `CustomDspAudioProcessor.kt` und `SetAudioAnalyzer.kt` < 250. Audio-Thread: keine Allokationen, Locks, Logs oder I/O. Canvas-Draw: keine Allokationen.
5. Persistierte Felder mit Defaults und tolerantem JSON; DataStore niemals destruktiv migrieren. Neue/entfernte Kotlin-Dateien in derselben Änderung in der Routing Map nachführen.
6. Codeänderungen samt betroffener Doku und Tests committen. Keine Binär-/Audiodateien. Geräteverhalten nur als geprüft melden, wenn es am Gerät geprüft wurde.
7. APK-Dateiname: `GainBoy-v<versionName>-<versionCode>-<variant>.apk`; `versionCode` in CI = `GITHUB_RUN_NUMBER`. Auch der GitHub-Artifact-Name enthält die Buildnummer.

## CI-Laufstatus

| Task | Commit | CI-Run | Status | Nacharbeit |
|---|---|---|---|---|
| Worker-Deklarationen im Architekturtest | `88b46ed` | [47609306714](https://github.com/MrLongNight/GainBoy/actions/runs/47609306714), [47609664853](https://github.com/MrLongNight/GainBoy/actions/runs/47609664853), [47623244886](https://github.com/MrLongNight/GainBoy/actions/runs/47623244886) | failure | Runs 567/568: `worker` fehlte in `analyzerDiagnosticsAreRuntimeOnlyAndNotPartOfTheRoomSchema`. Run 569: vorherige Ergänzung erzeugte eine doppelte Deklaration in `roomCachesWaveformAndLoudnessOnlyForMatchingMediaStoreFingerprints` (Zeilen 93/96) und ließ die Referenz bei Zeile 153 offen. Korrektur: Duplikat entfernt und Variable im richtigen Test lokal deklariert; erneute CI-Verifikation ausstehend. |

## Verbindliche Entscheidungen

## Verbindliche Entscheidungen

- **E1 Pre-Gain:** Konstant −6 dB (`GainPolicy.PRE_GAIN_DB`). Der Track-Trim wird relativ dazu berechnet; Pre-Gain + Trim ergibt den Gesamtgain zum Ziel.
- **E2 Analyse:** Batch beim App-Start und über „Alle Sets neu analysieren“. Wiedergabe startet keine Analyse. Nicht analysiert → nur Pre-Gain.
- **E3 Limiter:** Nur Ceiling, Lookahead und Release sind bedienbar. Drive und Makeup bleiben 0.
- **E4 Peak-Regel:** `min(Lautheits-Gain, Peak-Gain)`; aktive Grenze LOUDNESS / PEAK / CLAMP wird protokolliert. Algorithmusänderungen erst nach Messdaten.
- **E5 Meter:** RETRO_GBC nutzt `RetroMetering`, modern nutzt `OutputMeters`; gemeinsame Telemetrie in `OutputMeterTelemetry`.
- **E6 Akku-Link:** Entfernt. Bei Abbruch der Analyse im Nubia-Hintergrundbetrieb wieder einführen.
- **E7 System Boost:** Logik unverändert; Text beschreibt Kopfhörer-Bindung und Pause während GainBoy-Wiedergabe.

## Phase 2 — Analyzer-Performance

- [x] Laufzeitdiagnostik: unabhängiger 5-s-Heartbeat mit Phase, Medienfortschritt, Stall-Alter, CPU, Decoder-Operation, Extractor-/Codec-Wartezeiten, PCM-Zeit, Timeouts und Sample-Zähler; partielle Snapshots bleiben bei Abbruch/Fehler erhalten. Null-Limiter-Messungen werden nicht mehr sekündlich protokolliert.
- [x] PCM-Block-Verarbeitung: wiederverwendeter Float-Puffer und `LoudnessAccumulator.addInterleaved(samples, count)`; Ergebnisgleichheit durch JVM-Tests und CI bestätigt.
- [x] PCM16-Hot-Path: Decoder-ByteBuffer direkt mit derselben Float-Quantisierung akkumulieren, ohne Zwischen-`FloatArray`; Modulo-Prüfung pro Audio-Frame durch inkrementellen Block-Schwellwert ersetzen. Parität zu Float-Referenz und Fenstergrenzen durch JVM-Tests absichern.
- [x] ✋ **Kurzvalidierung am Gerät (Build 560):** dieselbe Datei in zwei kurzen Läufen geprüft. Der erste Lauf lag bei 7,10×, der zweite stabil bei 6,27–6,33×; Build 556 zeigte zuvor 7,47× im ersten und etwa 6,1× in frühen Messpunkten. `accumulationMs` blieb bei etwa 50–52 % der Laufzeit. Ergebnis: kein belastbarer Performance-Gewinn durch den PCM16-Hot-Path; weitere Optimierungen erst nach interner Profilierung.
- [ ] ✋ **PCM16-Unterprofilierung am Gerät:** 20–30 Sekunden messen und `pcmProfiledFrames`, `pcmFilterSampledUs` sowie `pcmEnergySampledUs` vergleichen. Nur den nachweislich dominanten Teil optimieren.
- [ ] ✋ **K-Filter-FMA A/B:** Auf Android 13+ denselben Track 20–30 Sekunden mit Build 567 (ohne FMA) und dem FMA-Build vergleichen; Realtime-Faktor, `accumulationMs` und Filter-Stichproben messen. Nur bei reproduzierbarer Verbesserung beibehalten.
- [x] Room-Loudness-Schreibvorgänge nach jedem Insert per Read-back verifizieren; Batch bei Cache-Initialisierungs-, Lese- oder Schreibfehlern abbrechen, statt ohne Persistenz weiterzulaufen.
- [ ] ✋ **Cache-Persistenz nach Neustart:** Einen Track erfolgreich analysieren, App-Prozess vollständig beenden und neu starten; der erneute Scan muss für diesen Track `cacheMatched=1` und `cacheFingerprintMismatch=0` erkennen. Erst dieser Gerätetest bestätigt Persistenz über einen Prozessneustart.
- Datenquellen-Wechsel und asynchroner MediaCodec sind derzeit nicht freigegeben: nur nach Messlauf 2 bei belegtem Extractor-/Decoder-Engpass neu bewerten.

## Phase 4 — Gain-Pipeline

Ziel: Input → fester Pre-Gain → statischer Track-Trim → Lookahead-Limiter → Metering-Tap.

- [x] **4.4 Settings und Limiter:** `preGainDb` aus `DspSettings` entfernen; verschachteltes `limiter`-Objekt und Feldnamen erhalten. `freezeForHandoff` erzwingt `driveDb = 0` und `makeupDb = 0`; beide Regler aus `LookaheadLimiterPanel` entfernen.
- [x] **4.5 Metering:** `agcGainDb` in `trimGainDb` umbenennen. Den tatsächlich angewendeten/geglätteten Trim veröffentlichen, nicht den Zielwert `automaticTrimDb`. Betroffene Modelle, Stage, Telemetrie, Tests und Audit-Assertions aktualisieren.
- [x] **4.6 ViewModel-Audit:** Die erwarteten Aufrufe `applyAutomaticAnalysisTrim`, `automaticTrimState.applyAnalysis(...)`, `settings.copy(automaticTrimDb = ...)` und `resetForTrack` erhalten; Mathematik unterhalb dieser Grenze ändern.

## Phase 5 — Level Meter und Spektrum

- [x] **5.1 Original-Pegel:** Vor Pre-Gain gemessene `inputPeakL/R` und `inputRmsL/R` über `meteringProvider()` im Canvas lesen. `CustomDspAudioProcessor` nicht erneut instrumentieren.
- [ ] **5.2 Dual-Anzeige:** In `OutputMeters` und `RetroMetering` Output-RMS-Segmente und Original-Pegel als schmale Markierung/zweite Leiste je Kanal darstellen; gemeinsame Zeichenhilfe in `ui/visualizer/`.
- [ ] **5.3 Gain-Leiste:** Separate Skala −12…+18 dB mit 0-dB-Markierung unter dem Pegel. SAFE/WARNING/CLIPPING-Farben des Pegelmeters unverändert lassen. Modus A: Gesamtgain; Modus B: Pre-Gain und Trim getrennt.
- [ ] **5.4 Minidisplays:** Pre-Gain, Trim und Gesamtgain in dB und Prozent (`10^(dB/20) × 100`) über `OutputMeterTelemetry` für beide Themes. Text per vorallokiertem `CharArray`; AGC-Beschriftung durch TRIM ersetzen.
- [ ] **5.5 Player-Toggles:** Spektrum unter das Level Meter im Player-Deck verlagern und aus Settings entfernen. `UiAppearanceSettings`: `showLevelMeter`, `showSpectrum`, `showPreGain`, `showTrim`, `showTotalGain`, `gainDisplayMode`; Setter, DESIGN-Schalter, Tests und Audit aktualisieren.

*✋ Sichtcheck in RETRO_GBC und modern: Original-/Output-Pegel, Gain-Leiste, Minidisplays und Toggles.*

## Phase 6 — Erklärtexte und Analyse-Tab

- [ ] **6.1 Audio-Texte:** Ziel-Lautheit erklärt die sofortige Neuberechnung des Trims ohne erneute Analyse. Limiter-Gr erklärt das erlaubte dauerhafte Begrenzen beim Anheben. Ceiling beeinflusst Trim; Lookahead/Release wirken live.
- [ ] **6.2 System-Text:** System Boost als experimentellen Zusatzverstärker für andere Apps beschreiben, nur mit Kopfhörer und pausiert während GainBoy spielt. Logfile-Export bleibt hier.
- [ ] **6.3 Gain-Kontext:** Pre-Gain als festen Headroom-Startwert erklären; Trim als pro Set berechnete Ergänzung zum Ziel unter Berücksichtigung von Peak-/Limiter-Budget.
- [ ] **6.4 Analyse-Liste:** Pro Set LUFS, Peak, Trim, aktive Grenze, Dauer und Status anzeigen. Neue DAO-Abfrage `getAllLoudness()` plus kleiner Controller. Wegen bestehender `verticalScroll`-Column keine `LazyColumn`; normale Column mit maximal 50 sichtbaren Zeilen und „Mehr anzeigen“.

*✋ Sichtcheck Analyse-Tab und Logfile-Export.*

## Phase 7 — Algorithmus und Gate-Validierung

- [ ] **7.1 `docs/ANALYSIS.md`:** BS.1770-4 K-Filter, 400-ms-Blöcke/100-ms-Hop, absolutes Gate −70 LUFS, relatives Gate −10 LU, 0,1-LU-Histogramm, Dual-Mono, Kanalgrenze, Sample-Peak statt True Peak und Verhalten bei Intro/Break/Outro dokumentieren.
- [ ] ✋ **7.2 Datenbasis:** Mindestens fünf Sets (typisch laut, langes Ambient-Intro, langer Break, sehr laut/geclippt, leise) analysieren. Logs für −10 LU, −15 LU, ohne relatives Gate und verworfenen Blockanteil sichern.
- [ ] **7.3 Entscheidung:** −10-LU-Standard beibehalten, solange die Abweichung zu −15 LU ≤ 1,5 LU ist. Größere Abweichung nach Gehör bewerten und E4 anhand der Häufigkeit der Peak-Begrenzung überprüfen.
- [ ] **7.4 Cache-Version:** Nur bei Algorithmusänderung Room-Version erhöhen und Audit-Assertion aktualisieren; App-Start analysiert den regenerierbaren Cache neu.
- [ ] **7.5 Analyse-Fallback:** Neues/fehlgeschlagen analysiertes Set → Pre-Gain; Analyse nur über Batch; gespeicherter Trim mit ca. 3-s-Fade; Fehler im Log.

## Phase 8 — Abschluss

- [ ] **8.1 `AGENTS.md`:** Alte Master-Bypass-/Advanced-DSP-Invarianten und „Aktiver Umbau“ entfernen; neue Reihenfolge, GainPolicy, Audio-Thread-Logging-Regel und Verweise auf `ANALYSIS.md`/`SCOPE.md` aufnehmen.
- [ ] **8.2 Doku:** README, Architektur-Referenz und Source Routing Map mit dem tatsächlichen Stand abgleichen.
- [ ] **8.3 Geräte-Checkliste:** Alte Abschnitte zu erweitertem DSP/Kalibrierung entfernen; Lautheitsvergleich, Fade, Limiter und Log-Export ergänzen. Setup: Nubia + JBL-In-Ears.
- [ ] **8.4 `TODO.md`:** Nur offene Gerätetests und Dependency-Updates belassen. Diese Datei löschen, wenn alle Aufgaben abgeschlossen sind.
- [ ] **8.5 Vollständige CI:** Debug, Release, JVM-/Architekturtests und Lint für den letzten `main`-SHA erfolgreich.

## Phase 9 — ✋ Gerätetest

- [ ] Nubia + JBL-In-Ears gemäß `docs/DEVICE_VALIDATION.md`.
- [ ] Zwei unterschiedlich laute Sets: gleiche wahrgenommene Lautheit?
- [ ] Wechsel von Pre-Gain zu Pre-Gain + Trim: Fade hörbar, aber unauffällig?
- [ ] Limiter ohne Pumpen/Clipping; Log zeigt die Limiter-Reduktion.
- [ ] PASS/FAIL, Commit und Android-Version in `docs/DEVICE_VALIDATION.md` eintragen.

## Nicht im Scope

System-Boost-Logik, Waveform (`AudioWaveformRepository`, Waveform-Composable), Dependency-Updates (siehe `TODO.md`).
