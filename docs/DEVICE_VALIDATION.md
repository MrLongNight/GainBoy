# GainBoy – Persönlicher Gerätetest

Diese Checkliste ist für die aktuelle private Nutzung gedacht. Ziel ist nicht eine allgemeine Android- oder Play-Store-Freigabe, sondern ein verlässlicher Alltagstest auf dem eigenen Gerät.

## Aktuelles Test-Setup

- **Smartphone:** Nubia (genaues Modell bei Gelegenheit ergänzen)
- **Kopfhörer:** JBL kabelgebundene In-Ears
- **Audioverbindung:** 3,5-mm-Klinke oder Adapter – tatsächlich verwendeten Anschluss eintragen
- **Weitere Geräte:** aktuell nicht erforderlich

Andere Hersteller, Bluetooth, USB-DACs, Tablets und zusätzliche Android-Versionen müssen derzeit nicht getestet werden.

## 1. Pflicht: kurzer Alltagstest

Diese Punkte nach einer neuen Version einmal durchführen. Die Schritte sind bewusst ohne zusätzliche Messgeräte oder Entwicklerwerkzeuge gehalten.

### Wiedergabe

- [ ] **Start und Pause:** Einen Titel starten, pausieren und fortsetzen. Die Wiedergabe muss jeweils direkt reagieren.
- [ ] **Titelwechsel:** Zwischen mindestens zwei Titeln wechseln. Der neue Titel muss starten und die Anzeige muss zum abgespielten Titel passen.
- [ ] **Hintergrundbetrieb:** Wiedergabe starten, GainBoy verlassen und das Display sperren. Die Musik muss weiterlaufen. Danach zurück zur App wechseln.
- [ ] **Mediensteuerung:** Während der Wiedergabe die Android-Medienbenachrichtigung bzw. Sperrbildschirm-Steuerung verwenden. Pause und Fortsetzen müssen funktionieren.
- [ ] **Springen im Set:** Bei einem längeren Titel an den Anfang, ungefähr in die Mitte und nahe ans Ende springen. Die Wiedergabe muss an der gewählten Stelle weitergehen.
- [ ] **Kopfhörer abziehen:** Während der Wiedergabe die JBL-In-Ears abziehen. GainBoy soll die Wiedergabe pausieren. In-Ears wieder einstecken und die Wiedergabe manuell fortsetzen.

### Klang und Bedienung

- [ ] **Normaler Klang:** Ein bekanntes Set einige Minuten hören. Auf Aussetzer, Knackser, unerwartete Lautstärkesprünge oder Verzerrungen achten.
- [ ] **Lautstärke:** Die Lautstärke am Nubia verändern. Sie muss sich nachvollziehbar und ohne plötzliche Pegelsprünge ändern.
- [ ] **Einstellungen:** Eine harmlose Einstellung ändern, GainBoy vollständig schließen und erneut öffnen. Die Einstellung muss erhalten bleiben.

### Bibliothek und Analyse

- [ ] **Musikbibliothek:** Prüfen, ob die eigenen Audiodateien angezeigt und abgespielt werden können.
- [ ] **Medienberechtigung:** Falls Android nach Zugriff auf Musik fragt, Zugriff erlauben. Die Bibliothek muss anschließend geladen werden.
- [ ] **Set-Analyse:** Ein längeres Set einmal analysieren lassen. Warten, bis die Analyse abgeschlossen ist; die App darf dabei nicht abstürzen oder die Wiedergabe anderer Titel dauerhaft blockieren.
- [ ] **Pipeline-Log-Export:** Im SYSTEM-Tab „LOGFILE EXPORTIEREN“ antippen und prüfen, dass das Android-Share-Sheet mit der Textdatei geöffnet wird.
- [ ] **Nur Log-Inhalt kopieren:** Im SYSTEM-Tab „NUR LOG-INHALT KOPIEREN“ antippen. Prüfen, dass eine Bestätigung erscheint und beim Einfügen ausschließlich der chronologische Logtext – ohne Dateiname, Pfad oder Share-Sheet-Anhang – eingefügt wird.

## 2. Optional: nur testen, wenn du die Funktion nutzt

Diese Punkte sind keine Voraussetzung für die normale private Nutzung. Nicht verwendete Funktionen können einfach übersprungen werden.

### Erweiterter DSP

- [ ] Advanced-DSP einschalten und zunächst nur eine Funktion verändern, z. B. EQ.
- [ ] Klangänderung bei geringer Lautstärke prüfen und anschließend wieder ausschalten.
- [ ] Dynamic Balancer und Sidechain AGC nur dann separat testen, wenn du sie tatsächlich verwenden möchtest.
- [ ] Prüfen, dass das Ausschalten von Advanced-DSP wieder zum normalen Klang zurückführt.

### Kalibrierung

- [ ] Einen Kalibrierungston starten, anhören und wieder stoppen.
- [ ] Prüfen, dass nach dem Stoppen kein Ton weiterläuft.
- Weitere Referenzfrequenzen nur prüfen, wenn du die Kalibrierungsfunktion verwenden möchtest.

### System Boost

- [ ] Nur testen, wenn System Boost bewusst aktiviert und verwendet wird.
- [ ] Prüfen, ob der Effekt bei angeschlossenen In-Ears aktiv ist und bei laufender GainBoy-Wiedergabe entsprechend der App-Logik deaktiviert wird.
- [ ] Nach dem Ausschalten der Funktion darf kein hörbarer Boost aktiv bleiben.

## 3. Später: erst bei konkreter Veröffentlichungsentscheidung

**Derzeit nicht durchführen.** Diese Punkte verursachen für die private Nutzung keinen sinnvollen Mehrwert und werden erst relevant, wenn eine Veröffentlichung tatsächlich geplant ist.

- Play-Store- und Foreground-Service-Deklarationen, insbesondere `specialUse`.
- Release-Signierung, minifizierte Release-APK und Installationsprüfung.
- Kompatibilitätstests auf zusätzlichen Herstellern, Android-Versionen und Geräten.
- Bluetooth-, USB-DAC-, Mono- und weitere Audio-Routing-Matrix.
- Umfangreiche Fehler-, Cache-Invalidierungs-, Abbruch- und Wiederanlauftests der Batch-Analyse.
- Formale Audio-Messungen von Limiter, Sample-Integrität und Master-Bypass mit externem Messaufbau.

Diese Liste ist kein Versprechen, dass die App auf anderen Geräten funktioniert. Sie hält lediglich fest, was vor einer möglichen Veröffentlichung zusätzlich geprüft werden müsste.

## Einfaches Testergebnis

Für den normalen Alltagstest reicht eine kurze Notiz. Ein kompliziertes Testprotokoll ist nicht nötig.

| Angabe | Eintrag |
|---|---|
| GainBoy-Version / Commit | |
| Nubia-Modell | |
| Android-Version | |
| Testdatum | |
| Ergebnis | `PASS` / `FAIL` |
| Auffälligkeiten | |

- **PASS:** Alle Pflichtpunkte funktionieren; keine störenden Audiofehler.
- **FAIL:** Ein Pflichtpunkt funktioniert nicht oder es treten hörbare Aussetzer, Knackser, Abstürze oder unerwartete Lautstärkesprünge auf.
- **Nicht getestet:** Optionale Funktionen einfach offen lassen. Sie verhindern keinen PASS für den normalen Alltagstest.

Bei einem Fehler reichen zunächst die betroffene Funktion, die Schritte zum Nachstellen und eine kurze Beschreibung. Logcat, Audioaufnahmen und Entwicklerwerkzeuge sind erst nötig, wenn ein Fehler anders nicht eingegrenzt werden kann.
