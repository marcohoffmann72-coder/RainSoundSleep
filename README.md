# RainSoundSleep

Android-App: Regengeräusche an, Bildschirm aus, entspannen.

## Installieren
Jeder Push baut automatisch eine APK (GitHub Actions → *Releases*). Auf dem Handy die neueste
`RainSoundSleep.apk` herunterladen und öffnen (ggf. „Installation aus unbekannten Quellen“ erlauben).
Updates lassen sich direkt über die vorhandene Version installieren (fester Signaturschlüssel in `keystore/`).

## Funktionen
- **Eigene Klang-Engine** (48 kHz, Float, Stereo): Aufnahmen werden als endlose Textur abgespielt –
  lange zufällige Ausschnitte mit Equal-Power-Überblendung, dadurch keine hörbare Loop-Wiederholung.
- **10 Regenarten** (Ziegeldach, Fenster, Gewitterregen, Zelt, Wald, Schirm, …) + Wind, Kaminfeuer, Bach.
- **Synthese**: Endlos-Regen (Spektrum an echten Aufnahmen gemessen), tropfende Regenrinne, tiefes Rauschen.
- **Gewitter**: 9 echte Donner + synthetisches Grollen, jeder Einschlag neu variiert (Entfernungsfilter,
  Tonhöhe, Panorama, Landschaftshall), Gewitterzellen, Regen schwillt nach nahem Donner an.
  Regler für Lautstärke, Häufigkeit, Entfernung, „Donner jetzt“.
- **Perspektive** Draußen ↔ Drinnen (dämpft alles außer dem Kamin), **Lebendigkeit** (natürliche Regenwellen).
- **Schlaf-Timer** mit einstellbarem Ausblenden; am Ende wird die Wiedergabe gestoppt und die App geschlossen.
  „+15 min“ direkt aus der Benachrichtigung.
- **Schlafmodus**: schwarzer Bildschirm, minimale Helligkeit, gedimmte wandernde Uhr (OLED-schonend).
- **Favoriten**, 10 Szenen, **Dashboard** mit Statistik (Heute, 7 Tage, Serie, Wochen-Diagramm).
- Läuft im Hintergrund (Foreground-Service), Sperrbildschirm-Steuerung, Audio-Fokus (Anrufe),
  Pause beim Trennen von Kopfhörern, Limiter gegen Übersteuerung.

## Entwicklung
- `tools/build_sounds.py <rohdaten> app/src/main/assets/sounds` erzeugt die Klangdateien neu.
- Quellen und Lizenzen: [SOUNDS.md](SOUNDS.md)
