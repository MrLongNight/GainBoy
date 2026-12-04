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
- Nach jedem Commit unmittelbar mit dem nächsten eindeutig spezifizierten Task fortfahren; nicht auf CI warten oder pollen.
- Bei jedem folgenden Commit die Status aller offenen CI-Läufe in der Tabelle der aktiven Audio-Pipeline-TODO einmalig prüfen. Bei einem fehlgeschlagenen Lauf den Job-Log auswerten und die konkrete Ursache im unmittelbar nächsten passenden Commit beheben.
- Der Android-CI-Workflow muss SHA-spezifische Concurrency-Gruppen und `cancel-in-progress: false` verwenden, damit Folge-Commits bereits laufende Prüfungen nicht abbrechen.
- Höchstens drei offene, aktive oder fehlgeschlagene Läufe in der CI-Tabelle führen; erfolgreich verifizierte bzw. behobene Läufe daraus entfernen.
- Kein Build-, Test-, Lint- oder Geräte-Gate als bestanden melden, wenn es nicht tatsächlich ausgeführt wurde.
- Physische Geräteprüfungen sind separat; bei fehlender Hardware `NOT VERIFIED` dokumentieren, niemals aus JVM-Tests ableiten.

## Aktiver Umbau
Die aktuelle Audio-Pipeline-Überarbeitung ist in [TODO GainBoy Audio-Pipeline Überarbeitung (v2)](<docs/TODO GainBoy Audio-Pipeline Überarbeitung (v2).md>) verbindlich beschrieben.

Solange dieses Dokument offen ist, hat es Vorrang vor den nachfolgenden bisherigen Audio-Invarianten zu Master-Bypass, Advanced-DSP und DSP-Reihenfolge. Diese drei Vorgaben gelten für die laufende Überarbeitung nicht; die endgültigen Invarianten werden in Phase 8 des Aufgabendokuments neu formuliert. Alle übrigen Regeln dieses Leitfadens, insbesondere Echtzeit-, Threading-, Persistenz- und CI-Regeln, bleiben gültig.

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

## Source routing map
- Die vollständige Pfadzuordnung aller Kotlin-Quell- und Testdateien liegt in `docs/SOURCE_ROUTING_MAP.md`.
- Der Architekturtest `routingMapListsEverySourceAndMirroredTestFile()` prüft jeden Pfad gegen den tatsächlichen `app/src/`-Baum.
- Jede Kotlin-Datei-Neuanlage, Verschiebung oder Löschung erfordert eine Aktualisierung der Routing Map im selben Commit.


## Dependency- und Lint-Policy
- Android/Kotlin/Gradle-Versionen immer als kompatiblen Toolchain-Satz prüfen; niemals einzelne Renovate-Höchstversionen blind übernehmen.
- Für KGP 2.4.21 gelten laut offizieller Kotlin-Matrix Gradle 7.6.3–9.7.0 und AGP 8.5.2–9.3.1 als vollständig unterstützt.
- Kotlin 2.5.0 erweitert die vollständig unterstützten Grenzen auf Gradle 8.14–9.8.1 und AGP 8.8.2–9.4.1. Gradle 9.9.x nur nach explizitem CI-Nachweis und Bewertung der Kotlin-Warnhinweise verwenden.
- Renovate-Mindestalter von drei Tagen und `timestamp-required` nicht umgehen. Bei frischen Releases den frühesten zulässigen Zeitpunkt dokumentieren und danach die kompatible Toolchain gemeinsam aktualisieren.
- `lint.xml` enthält eng begrenzte, begründete Unterdrückungen für bewusst zurückgehaltene Dependency-Versionen, das Google-Play-konforme targetSdk 36 und den absichtlich exportierten MediaSessionService. Nach dem jeweiligen Upgrade/Policy-Wechsel Unterdrückungen erneut prüfen und entfernen.
- Keine allgemeine Lint-Baseline und keine pauschalen Warnungsunterdrückungen erstellen.
