# Klangquellen

Alle Aufnahmen werden mit `tools/build_sounds.py` aus den Originalen erzeugt: 48 kHz Stereo,
20-Hz-Hochpass, ruhigster Ausschnitt (ohne Klopfer/Knackser), Lautheit nach EBU R128 angeglichen,
True-Peak ≤ −1 dBFS, Ogg Vorbis q7.
Donner: einzelne Einschläge/Grollen ohne Tonhöhenänderung geschnitten, der Regen der Original-Aufnahme
spektral entfernt (damit nur der Donner über dem Regen der App liegt),
jeweils an den lautesten 4 Sekunden angeglichen.

| Datei | Original | Urheber | Lizenz |
|---|---|---|---|
| rain_roof | [Soft rain on a tile roof](https://freesound.org/s/466241/) | richwise | CC0 |
| rain_window | [Rain from Half Open Window 2](https://freesound.org/s/158689/) | RutgerMuller | CC0 |
| rain_storm | [Rain and Thunder Ambience Tübingen](https://freesound.org/s/369547/) | Sheyvan | CC0 |
| rain_rooftop | [Freesound 394600](https://freesound.org/s/394600/) | Simon Spiers | CC0 |
| rain_garden | [Rain](https://freesound.org/s/524605/) | alex36917 | CC BY |
| wind | [Wind on bushes …](https://freesound.org/s/711106/) | felix.blume | CC0 |
| stream | [Relaxing River Sound](https://freesound.org/s/722875/) | IceVFX | CC0 |
| waves | [Crashing Waves - Pacific Ocean](https://freesound.org/s/817075/) | SecureSubset | CC0 |
| crickets | [Crickets (close recording)](https://freesound.org/s/476672/) | felix.blume | CC0 |
| birds | [Forest quiet atmosphere with some birds](https://freesound.org/s/414098/) | felix.blume | CC0 |
| rain_heavy | [rain heavy constant on large plastic roof](https://freesound.org/s/406502/) | kyles | CC0 |
| rain_tent | [heavy rain on a small tent](https://freesound.org/s/592997/) | Petrosilia | CC0 |
| rain_forest | [Light rain in a field of bananas trees](https://freesound.org/s/512334/) | felix.blume | CC0 |
| rain_woods | [rain in the forest atmo field recording](https://freesound.org/s/536843/) | Garuda1982 | CC0 |
| rain_umbrella | [Rain Under Umbrella - Gutter Close](https://freesound.org/s/672721/) | DaniloSFX | CC0 |
| rain_skylight | [Rain on the House Roof Window #001](https://freesound.org/s/833924/) | bassimat | CC0 |
| fireplace | [(binaural) fire crackling](https://freesound.org/s/734248/) | yfjesse | CC0 |
| rain_leaves | [Rain close up on leaves](https://freesound.org/s/874301/) (Mono; rechter Kanal 41 s versetzt) | gyzhor | CC0 |
| rain_coast | [Outdoor Rain with Distant Ocean](https://freesound.org/s/571005/) | el_boss | CC0 |
| rain_spring | [gentle steady spring rain city](https://freesound.org/s/852917/) | Garuda1982 | CC0 |
| rain_warm | [Rain Loop 3](https://freesound.org/s/584943/) | richwise | CC0 |
| rain_near | [Rain and Rain Drops (Binaural Audio)](https://freesound.org/s/393535/) | FreeToUseSounds | CC0 |
| rain_soft | Klangsammlung von [Moodist](https://github.com/remvze/moodist) | Pixabay / Freesound | Pixabay-Lizenz bzw. CC0 |
| thunder_near_1 | [Close lightning strike 2018 07 07](https://freesound.org/s/434359/) | csengeri | CC0 |
| thunder_near_2–3, thunder_far_5 | [Thunder](https://freesound.org/s/195259/) | Aidref | CC0 |
| thunder_near_4 | [Thunder Clap](https://freesound.org/s/194364/) | Dave Welsh | CC0 |
| thunder_near_5 | [Thunder2](https://freesound.org/s/267551/) | Yoyodaman234 | CC0 |
| thunder_near_6 | [Thunder](https://freesound.org/s/128307/) | DiArchangeli | CC0 |
| thunder_near_7–8 | [Thunder](https://freesound.org/s/546677/) | trezz77 | CC0 |
| thunder_mid_1 | [Heavy Thunder Strike - no Rain](https://freesound.org/s/446753/) | BlueDelta | CC0 |
| thunder_mid_2, thunder_far_1 | [Thunder, distant rolling boomy](https://freesound.org/s/572443/) | TRP | CC0 |
| thunder_mid_3, thunder_far_2–4 | [Thunder, dry distant rolling](https://freesound.org/s/717890/) | TRP | CC0 |

Bezogen über die Open-Source-Projekte omarchy-ambient (CC0-Schnitte), still-sounds, Blanket und Moodist.
Synthetische Klänge (Endlos-Regen, Regenrinne, tiefes und rosa Rauschen, Klangteppich und Meeresatmen für die Atemübung) erzeugt die App in Echtzeit.

Das Regenfenster im Hintergrund ist ein eigener Shader (`ui/RainWindow.kt`, ab Android 13; davor ein daraus gerendertes Standbild). Die Szenenbilder sind generativ gemalt (`tools/art/render.html`, mit Chromium gerendert) und gehören zur App.
