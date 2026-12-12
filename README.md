# RainSoundSleep

Android-App: Regengeräusche an, Bildschirm aus, entspannen.

## Installieren
Jeder Push baut automatisch eine APK (GitHub Actions → *Releases*). Auf dem Handy die neueste
`RainSoundSleep.apk` herunterladen und öffnen (ggf. „Installation aus unbekannten Quellen“ erlauben).
Updates lassen sich direkt über die vorhandene Version installieren (fester Signaturschlüssel in `keystore/`).

## Funktionen
- **Eigene Klang-Engine** (48 kHz, Float, Stereo): Aufnahmen werden als endlose Textur abgespielt –
  lange zufällige Ausschnitte mit Equal-Power-Überblendung, dadurch keine hörbare Loop-Wiederholung.
- **Sofortiger Start**: Aufnahmen werden gestreamt dekodiert (Regen klingt nach ~0,1 s), der letzte Mix wird
  schon beim App-Start vorgeladen, Donner lädt getrennt im Hintergrund.
- **10 Regenarten** (Ziegeldach, Fenster, Gewitterregen, Zelt, Wald, Schirm, …) + Wind, Kaminfeuer, Bach,
  Meer, Grillen, Morgenvögel.
- **Synthese**: Endlos-Regen (Spektrum an echten Aufnahmen gemessen), tropfende Regenrinne, tiefes und rosa Rauschen.
- **Redesign mit Regenbildern**: jede Szene hat ein eigenes Bild; auf der Startseite fällt animierter Regen
  darüber und bei Gewitter blitzt es – *vor* dem Donner, mit realistischer Verzögerung je nach Entfernung.
- **Ruhe-Bereich** gegen Unruhe und Schlafprobleme: Atem-Regen (Regen schwillt mit dem Atem an und ab;
  Kohärenz, 4-6, 4-7-8, Box), Panik-SOS, Programme (Gedankenkarussell, Einschlafhilfe, Durchschlafen,
  Ohrgeräusche), „Sorgen ablegen“ und Forschungskarten mit Quellen.
- **Klang-Einstellungen** (Mehr → Klang): Profile *Neutral, Warm & weich, Klar, Kopfhörer, Handy-Lautsprecher*,
  Tiefen/Höhen (±6 dB), Raumbreite, Kopfhörer-Raumklang (Crossfeed: leiser, gefilterter, 0,3 ms
  verzögerter Anteil der Gegenseite – weniger „Klang im Kopf“), Lautsprecher-Hochpass (150 Hz) und
  Nachtmodus (sanfte Dynamik). Änderungen sind beim Schieben sofort hörbar.
- **Klang-Feinabstimmung**: alle Ebenen auf ≈ −29 LUFS (±0,3 dB) eingemessen; ein Transienten-Zähmer mit
  2 ms Vorausschau dämpft einzelne extrem laute Tropfen und Knackser (Wald, Zelt, Schirm, Nieselregen,
  Kamin) um 6–12 dB, ohne den Grundklang anzutasten – nichts schreckt mehr aus dem Schlaf.
- **Atem-Übungen**: Szene eines nächtlichen Teichs mit Polarlicht, Mondsichel samt Lichtpfad auf dem
  Wasser, Bergen, Nebel, Glühwürmchen, Sternschnuppen, Schilf und Seerosen – Lichtkugel mit sich öffnender Blüte,
  Spiegelung im Wasser, Wellenringe bei jedem Ausatmen, Regentropfen auf dem Wasser, Zyklus-Ring, Countdown.
  Bildgenaue Uhr, gekoppelt an die gemessene Audio-Latenz (auch Bluetooth). Der Regen folgt dem Atem
  sample-genau: sanft ±4 dB und etwas heller/dunkler, dazu eine Klangschale bei jedem Wechsel. Neu: Seufzer-Atmung
  (Cyclic Sighing, Balban et al., Cell Reports Medicine 2023).
- **Neue Feldaufnahmen** (Freesound, CC0, volle Bandbreite, 120-s-Ausschnitte): Starkregen, Zelt,
  große Blätter, Wald, Regenschirm, Dachfenster, binaurales Kaminfeuer – ersetzen kurze, teils auf 11 kHz
  beschnittene MP3-Clips. Neue Szenen „Unterm Dachfenster“ und „Grüner Regen“.
  Dazu zwei helle, klare Aufnahmen – „Blätterregen“ (ganz nah) und „Regen an der Küste“ –, die in den
  Szenen den synthetischen Regen ersetzen.
- **Modernes Erscheinungsbild**: Schrift Manrope, Polarlicht-Hintergrund, Karten aus Milchglas.
- **Klangfarbe**, **Sanft-Modus** (Kompressor gegen Lautstärkespitzen) und **Einschlaf-Kurve**
  (über die Timer-Dauer leiser und dunkler).
- **Schlaftagebuch**: morgens ein Tipp „Wie hast du geschlafen?“ – zeigt, nach welchem Regen du am besten schläfst.
- **App-Shortcuts** (Icon gedrückt halten): Gewitternacht, Tiefschlaf, Atem-Regen.
- **4 Homescreen-Widgets**: Player, Kompakt, Szenen (4 Favoriten), Uhr mit nächstem Wecker.
- **Sanft aufwachen**: Regen läuft die Nacht durch, 15 min vor der Weckzeit wird er leichter und Morgenvögel erwachen.
- **Gewitter zieht vorbei**: das Gewitter nähert sich, zieht über dich hinweg und entfernt sich wieder.
- **Atem-Vibration**: Ein- und Ausatmen werden auch mit geschlossenen Augen spürbar angekündigt.
- **Start-Diagnose** unter „Mehr“: misst die Zeit bis zum ersten Ton und zeigt die Audio-Ausgabe.
- **Gewitter**: 16 echte, ungefilterte Donner-Aufnahmen (CC0) in drei Entfernungen – nahe Krachen,
  schwere Einschläge, fernes Grollen. Kein Umpitchen, kein künstlicher Hall: die Entfernung wählt die
  passende Aufnahme, dazu nur ein sanfter Luftfilter. Gewitterzellen, Regen schwillt nach nahem Donner an.
  Regler für Lautstärke, Häufigkeit, Entfernung, „Donner jetzt“.
- **Perspektive** Draußen ↔ Drinnen (dämpft alles außer dem Kamin), **Lebendigkeit** (natürliche Regenwellen).
- **Schlaf-Timer** (Dauer oder „bis Uhrzeit“) mit einstellbarem Ausblenden; am Ende wird die Wiedergabe gestoppt und die App geschlossen.
  „+15 min“ direkt aus der Benachrichtigung.
- **Schlafmodus**: schwarzer Bildschirm, minimale Helligkeit, gedimmte wandernde Uhr (OLED-schonend).
- **Favoriten**, 13 Szenen, **Dashboard** mit Statistik (Heute, 7 Tage, Serie, Wochen-Diagramm).
- Läuft im Hintergrund (Foreground-Service), Sperrbildschirm-Steuerung, Audio-Fokus (Anrufe),
  Pause beim Trennen von Kopfhörern, Limiter gegen Übersteuerung.

## Wecker

- Beliebig viele Wecker mit Wochentagen (Werktags / Wochenende / Täglich / Einmalig), Name und „Nächsten überspringen“
- Sanfte Weckklänge: Klangschalen & Vögel, Morgenvögel, Klangschalen, Bach, Meer, leiser Regen, Gewitter oder der System-Weckton – mit Probehören
- Sanft lauter werden (sofort bis 15 min, von −35 dB an), eigene Lautstärke, Vibration aus/sanft/stark
- Sonnenaufgang auf dem Bildschirm mit steigender Helligkeit
- Schlummern (5–20 min, 0×–unbegrenzt), Lautstärketasten schlummern
- Aufgaben zum Ausschalten: Rechnen (leicht/schwer) oder 3 s gedrückt halten
- Wach-Check: 3 min nach dem Ausschalten „Bist du wach?“ – sonst klingelt es erneut
- Automatisch aus nach 5–30 min mit Hinweis „Wecker verpasst“
- Schlafrechner (90-min-Zyklen) – mit einem Tipp einen Wecker stellen
- Schlafenszeit-Erinnerung mit Schlafziel, direkt mit „Regen starten“
- Morgenbildschirm mit Datum, Tipp und Schlafbewertung
- Läuft über `setAlarmClock` (exakt, auch im Doze), übersteht Neustart und Zeitumstellung; Hinweise zu Akku-Optimierung, Vollbild-Erlaubnis und Xiaomi-Autostart

## Schlaftagebuch & Schlaftherapie-Werkzeuge

- **Schlaftagebuch** nach dem *Consensus Sleep Diary* (Carney et al. 2012): Zubettgehen, Licht aus, Einschlafdauer,
  Aufwachen (Anzahl/Dauer), Aufwachen, Aufstehen, Qualität, Erholung, Anspannung, Nickerchen, Einflüsse
  (Koffein, Alkohol, Sport, Bildschirm, Stress …), „Drei gute Dinge“, Notiz. Vorausgefüllt aus Regen-Sitzungen,
  Wecker und Morgenbewertung.
- Auswertung: Schlafdauer, Zeit im Bett, **Schlafeffizienz**, Regelmäßigkeit, Schlafbalken, Einflüsse und Regen-Vergleich.
- **Schlaffenster** (Schlafkompression nach den Regeln der Schlafrestriktion, nie unter 6 h) mit Wecker + Erinnerung per Tipp.
- **PDF-Export** (Teilen oder Speichern) mit Zusammenfassung, Schlafbalken, Tabelle und Notizen – für Arzt oder Therapie.
- Geführte Übungen: **Progressive Muskelentspannung**, **Kognitives Mischen**, **5-4-3-2-1-Erdung**;
  **„Wach im Bett?“** nach Stimuluskontrolle und paradoxer Intention; Sorgen mit „kleinstem nächsten Schritt“.

## Entwicklung
- `tools/build_sounds.py <rohdaten> app/src/main/assets/sounds` erzeugt die Klangdateien neu.
- Quellen und Lizenzen: [SOUNDS.md](SOUNDS.md)
