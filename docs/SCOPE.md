# GainBoy – Scope der Audio-Pipeline-Überarbeitung

## Produktziel

GainBoy normalisiert die Lautstärke unterschiedlich lauter DJ-Sets automatisch auf ein einheitliches Ziel-Niveau. Bei Abweichungen wird der Algorithmus korrigiert, nicht der Nutzer.

GainBoy konzentriert sich auf die automatische Pegelvereinheitlichung über Set-Analyse. Funktionen, die dieses Ziel nicht direkt unterstützen, werden im Rahmen der verlinkten Überarbeitung entfernt. Waveform, Level Meter, System Boost und Limiter bleiben im Umfang.

## Verbindliche Standardentscheidungen

Die folgenden Entscheidungen gelten als Standard, bis der Nutzer ihnen widerspricht:

- **E1 – Pre-Gain:** Konstanter Pre-Gain von −6 dB (\`GainPolicy.PRE_GAIN_DB\`), auch für noch nicht analysierte Sets. Der Track-Trim wird relativ zum Pre-Gain berechnet, sodass Pre-Gain plus Trim den Gesamtgain zum Ziel ergibt.
- **E2 – Analyse-Auslösung:** Die Analyse wird weiterhin als Batch beim App-Start und über „Alle Sets neu analysieren“ ausgelöst. Die Wiedergabe startet keine Analyse. Nicht analysierte Sets erhalten ausschließlich den Pre-Gain.
- **E3 – Limiter-Panel:** Bedienbar bleiben nur Ceiling, Lookahead und Release. Drive und Makeup werden fest auf 0 gesetzt, weil sie die Lautheit an der Analyse vorbei verändern würden.
- **E4 – Peak-Regel:** Vorerst gilt weiterhin \`min(Lautheits-Gain, Peak-Gain)\`. Die aktive Grenze (LOUDNESS / PEAK / CLAMP) wird geloggt und angezeigt. Änderungen am Algorithmus erfolgen erst nach Auswertung der Messdaten.
- **E5 – Meter:** Standardtheme ist \`RETRO_GBC\` (\`RetroMetering\`); das moderne Theme verwendet \`OutputMeters\`. Beide Themes zeigen dieselben Neuerungen. Gemeinsame Werte liegen in \`OutputMeterTelemetry\`.
- **E6 – Akku-Link:** Der Akku-Optimierungs-Link wird entfernt. Falls die Analyse dadurch auf dem Nubia im Hintergrund abbricht, wird er wieder eingeführt.
- **E7 – System Boost:** Die System-Boost-Logik bleibt unverändert. Nur der Erklärungstext wird angepasst: Der Boost wirkt nur mit angeschlossenem Kopfhörer und nur, wenn GainBoy nicht spielt.
