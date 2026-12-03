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
- `CustomDspAudioProcessor`: den wiederverwendbaren Media3-Output-Buffer während `flush()` vorallokieren; pro `queueInput()` höchstens `BLOCK_FRAMES` ausgeben; nicht konsumierte Input-Bytes für den nächsten Aufruf stehen lassen; der 10-ms-Limiter-Tail muss in denselben Buffer passen.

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
- Dunkles Fundament.
- Akzente in Oliv, Magenta und Amber; konkrete Werte stehen in `ui/theme/Color.kt`.
- Monospace-Schrift mit tabellarischen Ziffern für Zahlenwerte.
- Keine Retro-Verkleidung.

## Routing Map (Verzeichnisebene)
- `dsp/math/`: plattformunabhängige Filter-, FFT- und weitere DSP-Mathematik.
- `dsp/stages/`: vorallokierte DSP-Stages einschließlich Limiter, EQ, Dynamics und Metering.
- `dsp/model/`: DSP-Settings, Presets, Metering-Snapshots und Thread-Handoff-Verträge.
- `dsp/DspChain.kt`: Reihenfolge, Konfiguration und Echtzeit-Orchestrierung der DSP-Stages.
- `dsp/CustomDspAudioProcessor.kt`: Media3-Adapter und begrenzte PCM-Buffer-Verwaltung.
- Analyse: `dsp/SetAudioAnalyzer.kt` decodiert lokal sequenziell; `dsp/LoudnessAccumulator.kt` und `dsp/SetAnalysisMath.kt` berechnen BS.1770-4-Lautheit; `dsp/SetAnalysisResult.kt` enthält das Ergebnis.
- `data/`: Preferences/DataStore, Preset-Serialisierung, Room-Analyse-Cache, Library, Fingerprints und Artwork/Waveform-Daten.
- `service/`: Media3-Playback-Service und Audio-Engine-Bridge.
- `systemboost/`: isolierter experimenteller System-Audio-Enhancer-Service, Kopfhörer-Erkennung und Aktivierungs-Policy.
- `worker/`: persistente Hintergrund- und Set-Analyse-Worker.
- `ui/state/`: ViewModels, Player-Zustand und Lifecycle-/Feature-Controller.
- `ui/screens/`: Player-, Settings- und App-Navigationsoberflächen.
- `ui/controls/`: wiederverwendbare DSP-Regler und Preset-Steuerungen.
- `ui/visualizer/`: Canvas-basierte Visualizer und Audio-Meter.
- Tests mirror the source package structure: Pure-JVM- und Architekturtests liegen unter `app/src/test/` in den entsprechenden Paketverzeichnissen.
- Diese Map wird nur angepasst, wenn ein Verzeichnis, eine Stage oder eine Verantwortung hinzukommt oder wegfällt, nicht bei jeder Dateiänderung.
