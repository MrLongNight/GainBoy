# GainBoy – Gerätevalidierung

Diese Checkliste deckt Verhalten ab, das sich nicht zuverlässig durch JVM-Tests oder Android CI beweisen lässt. Nur Tests mit realem Gerät bzw. tatsächlich verbundenem Audioausgabegerät als bestanden markieren.

## Testprotokoll

Vor dem Test dokumentieren:

- GainBoy-Commit / APK-Version
- Gerätemodell und Hersteller
- Android-Version und API-Level
- Audioausgabe (Kabel, USB-DAC, Bluetooth oder Gerätespeaker)
- Testdatum
- Ergebnis: `PASS`, `FAIL` oder `NOT VERIFIED`
- Bei Fehlern: Reproduktionsschritte, Logcat-Auszug und Audio-/Screen-Aufzeichnung, soweit verfügbar

Fehlt ein geeignetes Gerät oder ein Audioausgabegerät, Ergebnis `NOT VERIFIED`; keine Annahmen als Testergebnis eintragen.

## Playback und Medien-Session

- [ ] Start, Pause, Resume und Trackwechsel über die App-Oberfläche.
- [ ] Wiedergabe mit gesperrtem Display und im Hintergrund fortsetzen.
- [ ] System-Medienbenachrichtigung und externe Media-Session-Controls testen.
- [ ] App während aktiver Wiedergabe aus Recents entfernen; Wiedergabe muss gemäß Service-Design weiterlaufen.
- [ ] App entfernen, während der Player idle ist; kein verwaister Idle-Service darf zurückbleiben.
- [ ] Lange Sets seeken: Anfang, Mitte, Ende und wiederholte schnelle Seek-Bewegungen.
- [ ] Trackwechsel und Seek dürfen keine Knackser, unerwarteten Stillephasen oder hängende Wiedergabe erzeugen.

## Audio-Routing und Fokus

- [ ] Kabelgebundene Kopfhörer während Playback abziehen; Audio muss gemäß Audio-Becoming-Noisy-Policy pausieren.
- [ ] Bluetooth-/USB-Audio verbinden und trennen; Route-Wechsel und Wiederaufnahme prüfen.
- [ ] Audio-Fokus-Verlust und -Rückgabe durch eine andere App prüfen.
- [ ] Verhalten mit Mono- und Stereo-Ausgabe prüfen, soweit die Geräte dies unterstützen.

## DSP und Ausgabepegel

- [ ] Standardkette mit repräsentativem Material und bekannten Pegeln abhören.
- [ ] Gespeicherten Track-Trim beim Trackstart und Trackwechsel prüfen.
- [ ] Lookahead-Limiter mit Material nahe dem eingestellten Peak-Limit prüfen.
- [ ] Master-Bypass gegen unbearbeitetes Eingangsmaterial vergleichen; Pegel und Sample-Integrität mit geeignetem Testaufbau verifizieren.
- [ ] Advanced-DSP startet deaktiviert; EQ, Dynamic Balancer und Sidechain AGC einzeln aktivieren/deaktivieren.
- [ ] Kalibrierungstöne: alle Referenzfrequenzen, Lautstärke und Stop-Verhalten prüfen.
- [ ] Keine Übersteuerung oder unerwarteten Pegelsprünge beim Ändern der DSP-Settings.

## Bibliothek und vollständige Set-Analyse

- [ ] Medienberechtigung erteilen, verweigern und später erneut erteilen; Playback und UI dürfen nicht abstürzen.
- [ ] Bibliothek nach Medienänderung aktualisieren.
- [ ] Eine kurze Datei und ein langes DJ-Set vollständig analysieren; Dauer und Fortschritt plausibilisieren.
- [ ] Bereits analysierte unveränderte Datei erneut prüfen; Cache-Hit erwarten.
- [ ] Quelldatei ersetzen/ändern; Fingerprint muss den alten Cache ungültig machen.
- [ ] Batch-Analyse abbrechen und neu starten; bereits gespeicherte Ergebnisse müssen erhalten bleiben.
- [ ] Nicht unterstütztes oder beschädigtes Audio testen; Fehlerstatus anzeigen, Playback anderer Titel muss weiter funktionieren.
- [ ] App-/Prozess-Neustart während bzw. nach WorkManager-Aufgaben prüfen.

## System Boost (experimentell)

- [ ] Dienst nur nach expliziter Nutzeraktivierung starten.
- [ ] Verhalten mit unterstützten und nicht unterstützten Audioausgängen prüfen.
- [ ] Prüfen, dass der Effekt gemäß Policy pausiert/deaktiviert wird, wenn GainBoy selbst spielt.
- [ ] Deaktivieren, Kabel abziehen und Service-Neustart testen; kein globaler Effekt darf ungewollt aktiv bleiben.
- [ ] Hersteller- und Android-Version-spezifische Einschränkungen protokollieren.

## Persistenz und Release

- [ ] DSP-Presets, DSP-Settings und Appearance nach App-Neustart wiederherstellen.
- [ ] Cache-Verlust darf gespeicherte Nutzer-Einstellungen nicht löschen.
- [ ] Release-APK minifiziert installieren und die Kernpfade erneut testen.
- [ ] Vor Play-Release die `specialUse` Foreground-Service-Deklaration und den beschriebenen Zweck in der Play Console prüfen.

## Abschlusskriterien

- Keine offenen `FAIL`-Ergebnisse in den freigaberelevanten Kernpfaden.
- Alle nicht ausgeführten Prüfungen bleiben explizit `NOT VERIFIED`.
- Gerät, Android-Version, Audioausgabe und Commit sind dem Testergebnis zugeordnet.
- CI, JVM-Tests, Android Lint und physische Gerätevalidierung werden getrennt ausgewiesen.
