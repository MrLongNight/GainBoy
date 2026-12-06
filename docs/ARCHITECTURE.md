# GainBoy – Architekturreferenz

Stand: 03.12.2026  
Geprüfte Basis: `main` bei `971de06f2ed43939de775575c8421a84cb8adc03`  
Status: lebende technische Referenz; Implementierung und Tests unter `app/src/` bleiben maßgeblich.

## Zweck und Systemgrenzen

GainBoy ist eine lokale Android-App für lange Audio-/DJ-Sets. Die App besitzt ein Android-Modul (`:app`) und bündelt UI, Media3-Playback, DSP, lokale Medienanalyse und persistente Einstellungen.

- Kein Werbe-SDK, keine Analytics und kein Netzwerkzugriff als Produktanforderung.
- Lokale Audiodateien werden über Android-Medien-APIs gelesen.
- Playback und Set-Analyse sind getrennte Ausführungspfade.
- System Boost ist ein experimenteller Android-Systemeffekt außerhalb der normalen Media3-DSP-Kette.

Versions- und Build-Wahrheit liegen in `gradle/libs.versions.toml`, `app/build.gradle.kts` und `gradle/wrapper/gradle-wrapper.properties`; keine Versionsnummern aus dieser Doku als Upgrade-Anweisung behandeln.

## Architekturübersicht

Das Diagramm zeigt die Hauptgrenzen; Detailentscheidungen und konkrete Dateipfade stehen in den folgenden Abschnitten und in `AGENTS.md`.

```mermaid
flowchart TD
  subgraph UI["Presentation"]
    Activity["MainActivity"]
    Compose["Compose: Player + Settings"]
    ViewModel["PlayerViewModel + UI controllers"]
    Activity --> Compose --> ViewModel
  end

  subgraph Playback["Media3 playback"]
    Controller["MediaController"]
    Service["PlaybackService / MediaSessionService"]
    Exo["ExoPlayer + DefaultAudioSink"]
    Adapter["CustomDspAudioProcessor"]
    Chain["DspChain"]
    Controller --> Service --> Exo --> Adapter --> Chain
  end

  ViewModel --> Controller
  ViewModel <--> Bridge["DspEngineBridge"]
  Bridge <--> Chain

  subgraph AudioPath["Audio-thread processing order"]
    Gain["Combined pre-gain + cached static track trim ramp"]
    Limiter["Lookahead limiter"]
    Meter["MeteringTapStage"]
    Gain --> Limiter --> Meter
  end
  Chain --> Gain
  Meter --> Device["Android audio output"]

  subgraph Analysis["Offline analysis and cache"]
    WorkManager["WorkManager"]
    Batch["SetAnalysisBatchWorker / SetAnalysisWorker"]
    Library["AudioLibraryRepository / MediaStore"]
    Analyzer["SetAudioAnalyzer"]
    Cache["AudioAnalysisCacheRepository"]
    Room["Room: waveform + loudness cache"]
    WorkManager --> Batch
    Library --> Batch
    Batch --> Analyzer
    Batch --> Cache --> Room
    Analyzer --> Batch
  end

  subgraph Preferences["User preferences"]
    PrefRepo["DspPreferencesRepository"]
    DataStore["DataStore"]
    Appearance["UiAppearanceController"]
    PrefRepo --> DataStore
    Appearance --> PrefRepo
  end
  ViewModel --> PrefRepo

  subgraph SystemBoost["Experimental system boost (separate path)"]
    BoostService["SystemBoostService"]
    Effect["Global LoudnessEnhancer"]
    BoostService --> Effect
  end
```

## UI und Navigation

- `MainActivity` ist der Android-Einstieg.
- `AppRoot` stellt genau zwei Hauptziele bereit: Player und Settings.
- `PlayerViewModel` und spezialisierte Controller koordinieren Bibliothek, Queue, Waveform, Analyse, Metering und Darstellung.
- `WaveformController` wählt abhängig von der Playback-Position ein überlappendes, begrenztes Zeitfenster; `AudioWaveformRepository` decodiert nur diesen Bereich.
- Die Player-UI skaliert Fortschritt, Cursor und Scrubbing relativ zu `windowStartMs`/`windowEndMs`; nur Tracks kürzer als das angeforderte Fenster erscheinen vollständig.
- Settings sind über die Aktion oben rechts erreichbar.
- UI-Style und Farbvariante werden getrennt von DSP-Einstellungen gespeichert.
- Die Design-Tokens und Normalisierung liegen in `ui/theme/ThemeTokens.kt`; die Defaultwerte liegen in `data/UiAppearanceSettings.kt`.

## Playback- und DSP-Pfad

1. Der UI-Layer steuert die Wiedergabe über Media3 `MediaController`.
2. `PlaybackService` hält `ExoPlayer` und `MediaSession` im `MediaSessionService`.
3. `DspRenderersFactory` bindet `CustomDspAudioProcessor` in den `DefaultAudioSink` ein.
4. Der Adapter konvertiert PCM in vorallokierten Blöcken und übergibt die Samples an `DspChain`.
5. Settings werden über `DspEngineBridge` als unveränderliche Snapshots an die aktive Chain übergeben. Beim Formatwechsel synchronisiert der Adapter diesen Snapshot vor `DspChain.configure()`, damit der erste Block nicht mit einem veralteten Gain-Zustand startet.

### Reihenfolge der klangverändernden Stufen

```text
PCM input
  -> combined pre-gain + cached automaticTrimDb ramp
  -> lookahead limiter
  -> MeteringTapStage (measurement only)
  -> Android audio output
```

- `automaticTrimDb` basiert auf gespeicherten Messwerten der vollständigen Set-Analyse; es ist statischer Track-Trim und keine Live-Lautheitsregelung.
- Pre-Gain und statischer Track-Trim werden in einer gemeinsamen, begrenzten Gain-Rampe angewendet; der Trim wird mit 0,6 s Zeitkonstante geglättet.
- Der Lookahead-Limiter folgt direkt auf die kombinierte Gain-Rampe; danach misst der nicht klangverändernde Metering-Tap.
- Der Lookahead-Limiter ist die letzte klangverändernde Stufe und dient dem Peak-Schutz.
- Ein globaler Master-Bypass existiert nicht; veröffentlichte DSP-Einstellungen durchlaufen stets die Kette. Bei deaktiviertem Lookahead-Limiter beträgt dessen zusätzliche Latenz null.
- Audio-Offload und Float-Output bleiben deaktiviert, weil die aktuelle Custom-Processor-Pipeline auf den kontrollierten PCM-Pfad angewiesen ist.
- Formatwechsel, Buffer-Allokation und Filterkonfiguration gehören nicht in die Audio-Callbacks.

## Metering und Visualizer

GainBoy trennt zwei Metering-Pfade, damit hochfrequente Audio-Telemetrie nicht den gesamten UI-State invalidiert.

### Stereo-RMS/Peak
- `MeteringTapStage` veröffentlicht in ungefähr 25-ms-Fenstern über `StereoRmsEvents`.
- Der begrenzte `SharedFlow<Unit>` signalisiert nur, dass ein neuer Wert verfügbar ist.
- Die eigentlichen RMS-/Peak-Skalare liegen atomar und sequenzgesichert; `readLatest()` liefert einen unveränderlichen `StereoRmsFrame`.
- `OutputMeters` sammelt diesen Frame mit `collectAsStateWithLifecycle()`.

### Detaillierte Telemetrie
- `PlayerMeteringController` aktiviert detailliertes Metering nur im Vordergrund und kopiert den veröffentlichten Snapshot in zwei UI-eigene Buffer.
- Der Copy-Pfad ist über die Veröffentlichungssequenz abgesichert; der Audio-Thread-Buffer wird nie direkt als UI-Frame weitergereicht.
- Visualizer erhalten Provider-Lambdas; detaillierte Messwerte werden erst innerhalb der Canvas-/Draw-Phase gelesen.
- Screens und Navigation dürfen keine rohen hochfrequenten DSP-Snapshots sammeln.

### Laufzeitdiagnostik der Set-Analyse

- `SetAudioAnalyzer` hängt pro erfolgreicher Analyse ein `SetAnalysisDiagnostics`-Objekt an `SetAnalysisResult`; zusätzlich werden während des Laufs unveränderliche Telemetrie-Snapshots an den Worker gemeldet. Die tatsächlich verwendete PCM-Ausgabe-Kodierung wird mit protokolliert.
- Ein separater Coroutine-Heartbeat schreibt alle fünf Sekunden – unabhängig vom Decoder-Thread – Phase, Track-Prozent, Medienposition, verstrichene Walltime und Alter des letzten Medienfortschritts. Er bleibt auch aktiv, wenn ein synchroner Extractor-/Codec-Aufruf blockiert.
- Jeder Snapshot enthält MIME, Kanäle, Samplerate, Dateigröße, Decoder/Hardware-Kennzeichen, Prozess-CPU-Zeit, beobachteten Echtzeitfaktor, aktuelle aktive Operation samt Laufzeit, kumulierte Extractor-/Input-/Output-/PCM-Zeiten, Timeouts und bereits verarbeitete Samples.
- Decoder-Bereitschaft, Heartbeats, Cancellation und Fehler werden getrennt protokolliert. Bei Cancellation/Fehler bleibt der letzte partielle Snapshot erhalten; die Diagnose hängt nicht mehr von einem erfolgreichen Analyseabschluss ab.
- PCM16 wird direkt aus dem Decoder-ByteBuffer in den Loudness-Accumulator übernommen; dadurch entfällt der zusätzliche FloatArray-Konvertierungs- und Lese-Durchlauf. Andere PCM-Formate nutzen weiterhin den wiederverwendeten Float-Puffer. Die Blockfenster-Taktung verwendet einen inkrementellen Schwellwert statt einer Modulo-Operation pro Audio-Frame.
- Auf Android API 33+ verwendet der K-Filter eine FMA-Rekurrenz (fused multiply-add) für die Biquad-Zustandsaktualisierung; API 26–32 behalten die portable Multiplikations-/Additionsfolge. Das ist eine zu messende Laufzeitoptimierung, kein bereits bestätigter Gerätegewinn.
- `LoudnessAccumulator.result()` berechnet −10-LU-, −15-LU- und ungegate'te Lautheit sowie verworfene Blockanteile aus demselben Histogramm. Der produktive Wert bleibt weiterhin der −10-LU-Wert.
- Diagnosewerte sind bewusst flüchtig und werden nicht in Room persistiert. Die CPU-Angabe stammt aus der Prozess-CPU-Uhr; parallele App-Arbeit kann diesen Wert mit beeinflussen.

## Set-Analyse, Bibliothek und Speicherung

- `AudioLibraryRepository` liest lokale Tracks aus MediaStore.
- `SetAnalysisBatchWorker` verarbeitet ausstehende Sets sequenziell; abgeschlossene Ergebnisse werden vor dem nächsten Set gespeichert.
- `SetAnalysisBatchController` überführt die WorkManager-Fortschrittsdaten getrennt in Gesamtfortschritt und Fortschritt des aktuellen Sets; der Settings-Tab zeigt beide Werte. Der Bereich „Analyse & Anzeige“ ist beim Öffnen des Analyse-Tabs standardmäßig ausgeklappt.
- `SetAnalysisWorker` verarbeitet eine einzelne Track-Analyse.
- `SetAudioAnalyzer` dekodiert die vollständige Audiodatei nacheinander mit `MediaExtractor` und bei Bedarf `MediaCodec`; dekodiertes PCM wird nicht als vollständiger Track im Speicher gehalten.
- Der Analyzer liefert integrierte Lautheit, maximalen Peak, Dauer, Sample-Anzahl und Anwendbarkeit.
- `MediaStoreAudioFingerprintReader` schützt Cache-Lese- und Schreibvorgänge vor veralteten Ergebnissen nach Änderungen an Quelldateien.
- `AudioAnalysisCacheRepository` kapselt Room-Zugriffe für Waveform-Peaks und Loudness-Messwerte. Loudness-Schreibvorgänge werden direkt nach dem Insert per Room-Lesezugriff auf vollständige Gleichheit geprüft.
- Batch-Analyse startet keine Dekodierung, wenn Room-Initialisierung oder Cache-Lesezugriffe fehlschlagen. Ein nicht verifizierter Loudness-Schreibvorgang bricht den Batch ab; der Track wird nicht als erfolgreich gezählt.
- `analysis=cache_persisted` wird ausschließlich nach erfolgreichem Read-back protokolliert. Der Gerätestart nach Prozess-/App-Neustart muss zusätzlich einen passenden Cache-Hit nachweisen.
- `PendingAnalysisPolicy` enthält plattformunabhängige Regeln für ausstehende Analysen.
- Fehlerstatus besitzen zusätzlich einen persistenten Marker-Fallback; ein nicht analysierbares Audioformat darf Playback nicht blockieren.

### Persistenzgrenzen

| Speicher | Zuständigkeit | Migrationsregel |
|---|---|---|
| DataStore | DSP-Einstellungen und Appearance | Nicht destruktiv; neue Felder mit Defaults |
| Room | Regenerierbarer Waveform- und Loudness-Cache | Destruktives Fallback ist derzeit vorgesehen |
| SharedPreferences | Fallback-Marker für nicht analysierbare Dateien | Nur Fehlerstatus, keine DSP-Hauptkonfiguration |

Es werden keine vollständigen PCM-Dateien oder Audio-Rohdaten als Analyse-Cache persistiert.

## Pipeline-Protokoll
- Der SYSTEM-Tab stellt zwei getrennte Aktionen bereit: `LOGFILE EXPORTIEREN` öffnet das Android-Share-Sheet mit einer chronologisch zusammengesetzten Textdatei; `NUR LOG-INHALT KOPIEREN` legt ausschließlich den Logtext in die Zwischenablage. Die Clipboard-Aktion verwendet weder Share-Sheet noch Datei-Anhang.
- Die Exportdatei wird im dedizierten `cache/pipeline-logs/`-Pfad erstellt. `FileProvider` teilt nur diesen Pfad über `ACTION_SEND` und temporäre Lese-Berechtigung; Logtext wird nicht als Intent-Extra übertragen.
- `PipelineLog` nimmt Ereignisse ausschließlich außerhalb des Audio-Threads entgegen und schreibt sie über genau einen Hintergrund-Writer. Clipboard-Lesen und Dateiexport warten in derselben Writer-Queue, sodass bereits angenommene Einträge enthalten sind.
- `PipelineLogStore` kapselt UTF-8-Formatierung, Rotation, chronologische Zusammenführung ohne zusätzliche Trennzeilen und Exception-Formatierung ohne Android-Abhängigkeit, damit die Dateilogik mit JVM-Tests geprüft werden kann. Ohne vorhandene Logdatei liefert die Kopierfunktion einen leeren Inhalt statt eines Fehlers.
- Es bleiben höchstens zwei Dateien mit jeweils maximal 512 KB erhalten: die aktuelle Datei und die vorherige Rotationsdatei. Der Log-Kopf enthält App-Version, Build-Nummer, Gerätemodell und Android-Version.
- Der Analyse-Lebenszyklus protokolliert WorkManager-Enqueue, Wartezeit auf die Bibliothek, geladene Einstellungen und Bibliotheksgröße, Batch-Start, Scan-Zahlen (Bibliothek, versteckt, zu kurz, eligible/fingerprinted, fehlende Fingerprints, Cache-Einträge und ausstehende Sets), Start pro Set, Erfolg, Skip-Grund, Abbruch, Batch-Endstatus und Laufzeit. Fehler beim Fingerprint- und Cache-Scan werden pro URI-Hash erfasst; Preference-Fehler nennen ihre Phase.
- Cache-Lookups beim Trackwechsel unterscheiden Cache-Hit, fehlenden Eintrag, fehlenden/geänderten Quell-Fingerprint, nicht analysierbares Medium, fehlendes Cache-Ergebnis und nicht anwendbare Lautheitsanalyse.
- Beide WorkManager-Analysepfade protokollieren vollständige Analyse-Diagnostik, auch wenn optionale Timing-Diagnostik fehlt. Cache-/Persistenzfehler und Analysefehler enthalten Fehlerklasse, Cause-Chain und einen begrenzten Stack-Ausschnitt; URI-Werte werden nur als Schema plus Hash protokolliert.
- Room-Loudness-Schreibvorgänge werden vor `analysis=success` per Read-back verifiziert und anschließend als `analysis=cache_persisted` protokolliert. Ein Cache-Schreibfehler beendet den Batch statt unbemerkt weitere Tracks ohne Persistenz zu analysieren.
- Fällt die Room-Cache-Initialisierung oder ein Cache-Lese-/Schreibzugriff im Batch-Worker aus, wird der Fehler protokolliert und der Batch mit `Result.failure()` beendet. Es wird nicht ohne verwendbaren Cache weiter dekodiert.
- Export- und Clipboard-Anforderung, erfolgreicher Clipboard-Kopiervorgang und Fehler der beiden UI-Aktionen werden ebenfalls protokolliert. Die Kopie enthält ausschließlich die aneinandergehängten Logdatei-Inhalte, keine Dateinamen oder künstlichen Trenner.
- Der Reporter nutzt ausschließlich `PipelineLog.record()` außerhalb des Audio-Threads. Der Analyzer selbst schreibt keine Logs. Fehler beim Erzeugen oder Einreihen eines Log-Eintrags werden zusätzlich in Logcat gemeldet.
- Wiedergabe-Trackwechsel, Playing-/Playback-State-Übergänge, Player-Fehler sowie Trim/Pre-Gain/Gain-Grenze werden protokolliert. Limiter-Samples erscheinen höchstens einmal pro Sekunde und nur bei einer gemessenen Reduktion ab 0,1 dB; wiederholte Nullmessungen erzeugen kein Lograuschen. Kein Log-Aufruf erfolgt aus DSP-/Audio-Callbacks.

## System Boost (experimentell)

- `SystemBoostService` verwendet einen globalen `LoudnessEnhancer` außerhalb des Media3-Playback-Pfads.
- Der Dienst ist als `specialUse` Foreground Service deklariert und besitzt eine separate Nutzer-Einstellung.
- Verhalten und tatsächliche Wirkung hängen von Android-Version, Hersteller, Audio-Routing und angeschlossenem Ausgabegerät ab.
- Die sessionbasierte Integrationsvariante („Weg B“) ist nicht implementiert und bleibt explizit außerhalb des aktuellen Funktionsumfangs.
- Vor Release ist die Deklaration des konkreten `specialUse`-Zwecks in der Play Console zu prüfen.

## Code-Anker im Quellcode

Die folgenden Pfade sind relativ zu `app/src/main/java/io/github/mrlongnight/gainboy/`, sofern nicht anders angegeben.

| Grenze | Maßgebliche Dateien |
|---|---|
| Android-Einstieg und Navigation | `ui/MainActivity.kt`, `ui/screens/AppRoot.kt`, `ui/state/PlayerViewModel.kt` |
| Media3-Playback und DSP-Adapter | `service/PlaybackService.kt`, `dsp/CustomDspAudioProcessor.kt`, `service/DspEngineBridge.kt` |
| DSP-Reihenfolge und Stufen | `dsp/DspChain.kt`, `dsp/stages/LookaheadLimiterStage.kt`, `dsp/stages/MeteringTapStage.kt` |
| Stereo- und Detail-Metering | `dsp/model/StereoRmsEvents.kt`, `ui/state/PlayerMeteringController.kt`, `ui/visualizer/OutputMeters.kt` |
| Bibliothek und Analyse | `data/AudioLibraryRepository.kt`, `dsp/SetAudioAnalyzer.kt`, `worker/SetAnalysisWorker.kt`, `worker/SetAnalysisBatchWorker.kt` |
| Analyse-Diagnostik | `dsp/SetAnalysisDiagnostics.kt`, `dsp/SetAnalyzerPcmAccumulator.kt` |
| Analyse-Log Reporter | `worker/SetAnalysisLogReporter.kt`, `dsp/SetAnalysisGainDiagnostics.kt` |
| Analyse-Cache | `data/AudioAnalysisCacheRepository.kt`, `data/AudioAnalysisDatabase.kt`, `data/MediaStoreAudioFingerprintReader.kt` |
| Nutzerpräferenzen | `data/DspPreferencesRepository.kt`, `data/UiAppearanceSettings.kt`, `ui/state/UiAppearanceController.kt` |
| Playback-Logging | `ui/state/PlaybackPipelineLogger.kt`, `ui/state/PlayerViewModel.kt` |
| Pipeline-Protokoll | `data/PipelineLog.kt`, `data/PipelineLogStore.kt` |
| System Boost | `systemboost/SystemBoostService.kt`, `systemboost/SystemBoostPolicy.kt`, `systemboost/SystemBoostPreferences.kt` |
| Theme-Tokens | `ui/theme/ThemeTokens.kt` |

Diese Anker belegen die beschriebenen Hauptgrenzen; die vollständige Kotlin-Dateiliste ist separat in `docs/SOURCE_ROUTING_MAP.md` geführt und automatisiert geprüft.

## Architektur- und Testgrenzen

- `dsp/math/` und `dsp/stages/` enthalten plattformunabhängige DSP-Mathematik und Stufen.
- `CustomDspAudioProcessor` und `SetAudioAnalyzer` sind die Android-/Media3-Adapter-Ausnahmen im DSP-Bereich.
- Audio-Callbacks müssen ohne Heap-Allokationen, Locks, Logging, Blocking oder I/O laufen; bestehende Architekturtests prüfen bekannte verbotene Quellmuster.
- Die Musterprüfungen sind statische Gates und kein formaler Beweis für null JVM-Allokationen.
- Tests liegen unter `app/src/test/java` und spiegeln die Paketstruktur; Architektur-Audits sichern zusätzlich Quellgrenzen und Routing Map.
- `docs/SOURCE_ROUTING_MAP.md` enthält die vollständige dateigenaue Routing Map. Der Architekturtest prüft ihre Vollständigkeit; jede Kotlin-Datei-Neuanlage, Verschiebung oder Löschung erfordert eine Aktualisierung im selben Commit.

## Verifikation und Release

Die maßgeblichen lokalen Aufgaben sind:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug assembleRelease
./gradlew lintDebug
```

GitHub Actions `Android CI` führt Build/Tests und danach Lint aus; beide Schritte sind blockierend. Physische Geräteprüfungen werden in `docs/DEVICE_VALIDATION.md` geführt und dürfen nicht durch JVM-Tests ersetzt werden.

Die aktuelle Build-Konfiguration ist in `app/build.gradle.kts`, Abhängigkeiten in `gradle/libs.versions.toml`, Services und Permissions in `app/src/main/AndroidManifest.xml` definiert.
