# GainBoy – offene Arbeit

Nur tatsächlich offene Arbeit aufführen. Erledigte Implementierungsschritte und einmalige Commit-Historie gehören in Git, nicht in diese Datei.

## Blockierend: Code und CI

- [ ] **Lint-Fehler beheben:** Im aktuellen CI-Lauf 462 (Commit `971de06f2ed43939de775575c8421a84cb8adc03`) scheitert `lintDebug` an `UnsafeOptInUsageError` in `ui/state/PlayerViewModel.kt:77`. Die Verwendung von Media3 `SessionToken` benötigt das passende lokale `@OptIn(UnstableApi::class)` oder eine gleichwertig eng begrenzte Korrektur.
- [ ] **Lint-Warnungen prüfen:** Derselbe Lauf meldet zusätzlich 23 Warnungen. Jede Warnung bewerten; keine pauschale Baseline erstellen, um echte Probleme auszublenden.
- [ ] Nach Korrektur den vollständigen Gate-Lauf bestätigen: `assembleDebug`, `assembleRelease`, `testDebugUnitTest` und `lintDebug`.

Referenz: [CI-Lauf 462](https://github.com/MrLongNight/GainBoy/actions/runs/47221496994). Build, Release-Build und JVM-Tests waren in diesem Lauf erfolgreich; der Fehler trat im anschließenden Lint-Schritt auf.

## Geräte- und Release-Abnahme

- [ ] Die Checkliste in [docs/DEVICE_VALIDATION.md](docs/DEVICE_VALIDATION.md) auf realen Geräten durchführen und Ergebnisse mit Commit/Device/Android-Version dokumentieren.
- [ ] Vor Play-Release die `specialUse` Foreground-Service-Deklaration für System Boost in der Play Console prüfen.

## Bewusst zurückgestellt

- Session-basierter System-Boost („Weg B“) ist nicht implementiert und derzeit kein aktiver Auftrag. Nur bei expliziter Produktentscheidung wieder aufnehmen.
