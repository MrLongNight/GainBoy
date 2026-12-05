# GainBoy – Analyse- und Performance-Befunde

Stand: 05.12.2026

## Performance-Befunde

### Ausgangsbasis: statische Quellcode-Prüfung

Die alte Implementierung in `SetAudioAnalyzer.decodeStream()` hatte folgende Eigenschaften:

- Pro Schleifendurchlauf war ein Input-Dequeue mit bis zu 10 ms Wartezeit und anschließend ein Output-Dequeue mit bis zu 10 ms Wartezeit möglich.
- Je Durchlauf wurde höchstens ein Input- und ein Output-Puffer verarbeitet.
- Der Idle-Abbruch zählte 5.000 Poll-Durchläufe. Bei zwei blockierenden 10-ms-Dequeues konnte die Abbruchzeit theoretisch weit über 5 Sekunden liegen (bis etwa 100 Sekunden).
- `SetAnalysisProgress` meldete nach jeweils einer Sekunde Audiozeit; beide Worker schrieben jeden Callback unmittelbar mit `setProgressAsync` in WorkManager.

Das ist ein direkt aus dem Quellcode abgeleiteter Befund, **keine gemessene Geräte-Laufzeit**. Es erklärt einen vermeidbaren Warte- und Scheduling-Anteil, beweist aber nicht, dass die Analyse nach dem Fix bereits 20× Echtzeit erreicht.

### Maßnahmen in Phase 2

- `SetAnalyzerDecodeLoop` leert alle sofort verfügbaren Input-Puffer über `dequeueInputBuffer(0)` und alle sofort verfügbaren Output-Puffer über `dequeueOutputBuffer(info, 0)`.
- Nur wenn eine vollständige Runde weder Input noch Output bewegt hat, wartet genau ein Dequeue-Aufruf maximal 10 ms. Die Warteseite wird gewechselt, damit weder ein voller Input-Pufferpool noch ein noch nicht bereitstehender Output die andere Seite dauerhaft verdrängt.
- Ein Decoder ohne Fortschritt wird anhand verstrichener Wallzeit nach 5 Sekunden abgebrochen, nicht anhand einer willkürlichen Poll-Anzahl.
- Die beiden WorkManager-Worker veröffentlichen Progress nur bei einer neuen ganzzahligen Prozentzahl und mindestens 500 ms seit dem letzten asynchronen Progress-Schreibvorgang.
- `SetAudioAnalyzer.kt` ist nach dem Auslagern des Decode-Loops ein Orchestrator mit 115 Zeilen.

### Messlauf 1: Gerät Z2462N, Android 16, Build 513

Quelle: vom Nutzer exportiertes Pipeline-Log vom 05.12.2026. Analysiert wurde eine MP3-Datei mit 73.003.702 Bytes, 44,1 kHz, Stereo und 4.151.745 ms Audiodauer.

| Messwert | Wert | Anteil an Wallzeit |
|---|---:|---:|
| Wallzeit | 597.957 ms (9:57,957) | 100 % |
| PCM-Akkumulation inkl. PCM-Konvertierung | 304.047 ms | **50,85 %** |
| Extractor-Read | 18.246 ms | 3,05 % |
| Decoder Input-Wait | 42.336 ms | 7,08 % |
| Decoder Output-Wait | 33.435 ms | 5,59 % |
| Input + Output Wait | 75.771 ms | 12,67 % |

Echtzeitfaktor: 6,94×. Die gemessene Akkumulationszeit liegt damit deutlich über der in TODO 2.4 festgelegten Schwelle von 25 %. Task 2.4 ist datenbasiert freigegeben. Der Extractor-Anteil ist mit 3,05 % kein Anlass für den Umbau aus Task 2.5; die beiden Decoder-Warteanteile zusammen sind mit 12,67 % ebenfalls kein Anlass, bereits Task 2.6 (asynchroner MediaCodec) zu beginnen.

Die Prozess-CPU-Zeit beträgt 741.832 ms und liegt damit über der Wallzeit. Sie stammt aus der Prozess-CPU-Uhr und kann parallele App-Arbeit enthalten; sie ist deshalb kein isolierter CPU-Messwert des Analyzers und wird nicht als Beweis für CPU-Sättigung interpretiert. 33,43 % der Wallzeit entfallen außerdem auf Anteile außerhalb der vier separat gemessenen Zähler.

**Maßnahme:** Der PCM-Pfad wird auf blockweise Verarbeitung umgestellt. Die Konvertierung schreibt in einen pro Decode-Stream wiederverwendeten Float-Puffer; `LoudnessAccumulator.addInterleaved(samples, count)` verarbeitet Stereo-Samples paarweise. Die Sample-für-Sample-Referenz bleibt durch Gleichheitstests abgesichert.

**Noch offen:** Ein CI-/JVM-Erfolg belegt die Ergebnisgleichheit, nicht den Geschwindigkeitsgewinn auf dem Gerät. Messlauf 2 muss dieselbe Datei auf demselben Gerät analysieren. Erst der direkte Vergleich von Wallzeit und `accumulationMs` belegt, ob die Änderung schneller ist.
### Was noch nicht belegt ist

- Es gibt in diesem Commit keinen echten MediaCodec-/MediaExtractor-Gerätebenchmark.
- Die CPU-/Wallzeit-Verhältnisse und die tatsächlichen Zeitanteile für Extractor, Decoder-Waits und PCM-Akkumulation sind noch nicht auf einem Gerät gemessen.
- Die Zielmarke ≥ 20× Echtzeit (2-Stunden-Set ≤ 6 Minuten) ist daher **noch nicht als erreicht bestätigt**.
- Die Aufgaben 2.4 (Block-Verarbeitung), 2.5 (Datenquellen-Zugriff) und 2.6 (Async-Codec) bleiben an die Messanteile gebunden und werden nicht vorsorglich umgebaut.

## Lautheits-Validierung

`LoudnessAccumulatorGateTest` prüft synthetisch die im TODO festgelegten Referenzfälle: Stereo-Sinus bei 997 Hz und −23 dBFS Peak, ein um 25 dB leiserer Abschnitt unterhalb des relativen Gates, ein um 6 dB leiserer Abschnitt oberhalb des Gates, Stille und Mono gegen Dual-Mono-Stereo.

Die Mono-Behandlung ist bewusst Dual-Mono: Ein Mono-Sample wird in beide BS.1770-Kanäle geführt, damit das Ergebnis dem identischen Signal auf links und rechts entspricht. Ein Vergleich mit ffmpeg `ebur128` kann bei Mono deshalb ungefähr 3 LU abweichen; das ist bei einem Vergleich mit einem Mono-Ein-Kanal-Weighting zu berücksichtigen.

Der aktuell protokollierte Peak ist der maximale dekodierte Sample-Peak (`maxPeakDbfs`), kein oversampling-basierter True-Peak. Er darf nicht als dBTP-Messung interpretiert werden.

## Verifikationsgrenzen

JVM-Tests können die mathematische Verarbeitung synthetischer PCM-Signale verifizieren. Sie testen weder echte MP3-/AAC-/FLAC-/WAV-Decoder-Ausgaben noch die Laufzeit des konkreten MediaCodec-Implementierungspfads eines Geräts. Dafür bleiben reale Audiodateien und ein reproduzierbarer Vorher-/Nachher-Messlauf erforderlich.
