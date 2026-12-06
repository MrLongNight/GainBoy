# GainBoy – offene Arbeit

Nur tatsächlich offene Arbeit aufführen. Erledigte Implementierungsschritte und einmalige Commit-Historie gehören in Git, nicht in diese Datei.

## Dependency-Updates – zeitlich/kompatibilitätsbedingt zurückgestellt

- [ ] **Kotlin 2.5.0 + Compose BOM 2026.12.00:** beide wurden am 02.12.2026 veröffentlicht; bei der Drei-Tage-Regel frühestens ab 05.12.2026 übernehmen, Release-Zeitstempel unmittelbar vorher verifizieren.
- [ ] **KSP 2.3.15:** Release am 03.12.2026; frühestens ab 06.12.2026 übernehmen, Zeitstempel und Kompatibilität unmittelbar vorher verifizieren.
- [ ] **Toolchain gemeinsam aktualisieren:** AGP 9.5.3 und Gradle 9.9.3 nicht isoliert übernehmen. Mit Kotlin 2.5.0 ist AGP bis 9.4.1 vollständig unterstützt; Gradle 9.8.1 ist zwar vollständig unterstützt, weist laut Gradle-Release-Notes aber mehrere veröffentlichte Sicherheitslücken auf, die erst in 9.9.1/9.9.2 behoben wurden. Gradle 9.9.3 deshalb nur zusammen mit Kotlin 2.5.0 und nach erfolgreichem vollständigem CI-Gate übernehmen; Kotlin dokumentiert Nutzung über 9.8.1 als möglich, aber nicht mehr vollständig unterstützt.
- [ ] Nach erfolgreichem Update die temporären Dependency-/Toolchain-Unterdrückungen in `lint.xml` entfernen und `lintDebug` erneut ohne diese Unterdrückungen ausführen.

## Geräte- und Release-Abnahme

- [ ] Die Checkliste in [docs/DEVICE_VALIDATION.md](docs/DEVICE_VALIDATION.md) auf realen Geräten durchführen und Ergebnisse mit Commit/Device/Android-Version dokumentieren.
- [ ] Vor Play-Release die `specialUse` Foreground-Service-Deklaration für System Boost in der Play Console prüfen.

## Verifikationsregel

- [ ] Vor dem Abschluss muss Android CI für den exakten letzten `main`-SHA vollständig SUCCESS sein: Debug-Build, Release-Build, JVM-/Architekturtests und Lint.
- [ ] Geräteprüfung bleibt separat und darf nicht aus CI-Erfolg abgeleitet werden.
