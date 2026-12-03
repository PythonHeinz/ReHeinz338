# Vergleich: RH-338 gegen ReBirth RB-338 v2.01

Referenz: Propellerhead ReBirth RB-338 v2.01, Operation Manual (Kapitel Transport, Pattern, Synth, Drums, Mixer, Effekte, Song). Gegenstand: Funktion, nicht das Aussehen.
Stand: 03.12.2026. Gelesen: Handbuch; geprüft: Code der App (engine/, Racks.kt, MainActivity.kt). Nichts davon ist am Gerät nachgemessen.

Legende: ✔ gleich · ~ ähnlich oder vereinfacht · ✖ fehlt · ≠ abweichend

## 1. Transport

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Tempo | 20–500 bpm | 60–180 bpm | ≠ |
| Rewind / Vorlauf | je 10 Takte | Rewind = Takt 1, Vorlauf = 1 Takt | ≠ |
| Stop | Stop; im Stand: zum Loop-Start; nochmal: zum Songanfang (3 Klicks = Anfang) | Stop hält an, Position bleibt | ≠ |
| Play im Song-Modus | „continue“ ab aktueller Position | ab aktueller Position | ✔ |
| Taktanzeige mit ± | ja | ja | ✔ |
| Loop ein/aus, Start, Länge | ja | ja | ✔ |
| Pattern-/Song-Modus | ja; im Pattern-Modus kein Vor-/Rücklauf, REC ohne Funktion | ja | ~ |
| **REC-Taste** | nimmt im Song-Modus Pattern-Wechsel und Reglerbewegungen auf (Automation) | **öffnet WAV-Export** | ≠ |
| Shuffle-Menge (global) | Regler links vom Tempo; Mitte ≈ „Triolen-Gefühl“ | globaler Regler, max. 0,34 | ✔ |
| MIDI-/Sync-Anzeige, MIDI-Clock | ja | nein | ✖ |

## 2. Pattern-Bereich je Rack

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| 32 Patterns (4 Bänke × 8) | ja | ja | ✔ |
| Pattern-Wechsel am nächsten Anfang | ja | ja (am Anfang des Rack-Durchlaufs) | ✔ |
| Schrittzahl 1–16 pro Rack | ja, sofort wirksam | ja | ✔ |
| Rack ein/aus (Pattern-Schalter) | ja | über Mute | ~ |
| **Shuffle je Rack ein/aus** | ja | nur global | ✖ |
| Clear | ja | ja (CLR) | ✔ |
| Copy | Cut, Copy, Paste | nur COPY | ~ |
| Shift Pattern/Drum links/rechts | ja | nein | ✖ |
| Random (Pattern, Pitches, Accents, Drum) | ja | nein | ✖ |
| Alter (Pattern, Pitches, Accents, Drum) | ja | nein | ✖ |
| Transpose ±12 | ja | nein | ✖ |

## 3. Synth (Bass)

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Wellenform Saw/Square, Tune ±1 Oktave in Halbtönen, Cutoff, Reso, Env Mod, Decay, Accent | ja | ja (Tune ±12 Halbtöne) | ✔ |
| Pitch-Tasten setzen Tonhöhe | ja | ja | ✔ |
| **Pitch Mode** | nur: springt nach der Tonhöhe automatisch zum nächsten Schritt; aus = nie automatisch. Aus/an = zurück zu Schritt 1 | schaltet zwischen „Ton setzen“ und „Gate umschalten“, springt immer weiter | ≠ |
| Note/Pause: eine Taste mit Anzeige | ja | ja (seit 947b597) | ✔ |
| Down / Up (Oktave), beide = keine | ja | ja | ✔ |
| Accent, Slide pro Schritt | ja | ja | ✔ |
| Slide von einer Pause aus gleitet in die nächste Note | ja | nicht geprüft | ? |
| Gleiche Tonhöhe + Slide = lange Note | ja | nicht geprüft | ? |
| Back / Step, Umlauf am Ende | ja | ja | ✔ |
| Step-Anzeige | ja | ja | ✔ |
| Tap-Aufnahme (Rhythmus antippen setzt nur Noten, nie Pausen) | ja (Tab-Taste) | nein | ✖ |
| „Vintage Synth Sound“-Schalter | ja | nein | ✖ |

## 4. Drums

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| 808: 16 Klänge, 11 Slots, Alternativschalter (Tom/Conga, RS/Claves, CP/Maracas) | ja | ja (LC/MC/HC, CL, MA) | ✔ |
| Accent-Zeile, Accent-Pegel global | ja | ja | ✔ |
| OH/CH schließen einander | ja; 808: beide im selben Schritt = kurzes Open Hat; 909: beide = Open Hat | 808: CH würgt OH ab; Doppelschritt nicht geprüft | ~ |
| Parameter Level, Tune, Tone, Decay, Snappy (nur Snares), Attack (909-Bassdrum) | ja | ja (Zuordnung je Klang nicht einzeln geprüft) | ~ |
| 909: Flam-Taste und Flam-Regler | ja | ja | ✔ |
| Schalter der Alternativklänge Teil der Song-Automation | ja | nicht automatisierbar | ≠ |
| Tap-Aufnahme per Tastatur, Löschen mit Shift+Tab | ja | nein | ✖ |

## 5. Mixer und Effekte

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Fader, Pan, Delay-Menge, Mute, Pegelanzeige je Rack | ja | ja (zusätzlich Solo) | ✔ |
| Reihenfolge Dist → PCF → Comp, Delay danach als Send | ja | ja | ✔ |
| **PCF: nur ein Rack zur Zeit** | ja | **beliebig viele Racks** | ≠ |
| **Comp: nur ein Rack oder Master** | ja | **je Rack, plus Master** | ≠ |
| Dist: beliebig viele Racks, ein gemeinsamer Regler | ja | ja | ✔ |
| PCF-Muster | **34 feste Muster** (0–45 mit Lücken, 16tel und 32tel, Längen bis 28) | 24 feste Muster | ≠ |
| PCF: Modus LP/BP, Freq, Q, Amount, Decay | ja | ja (vier Fader: Freq, Reso, Depth, Mix) | ~ |
| Dist: Amount, Shape | ja | nicht einzeln geprüft | ? |
| Delay: Steps (16tel oder Achteltriolen), F.Back, Pan, an/aus | Länge bis 32 Triolen-Schritte | 1–16 Schritte | ≠ |
| Comp: Threshold, Ratio, Reduktionsanzeige | ja | ja | ✔ |
| Master-Fader, Master-Comp (Stereo) | ja | ja | ✔ |
| Mute nicht in der Song-Automation | ja | ja | ✔ |

## 6. Song

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Songlänge | bis 999 Takte | 64 Takte | ≠ |
| Pattern-Folge je Takt und Rack | ja | ja | ✔ |
| Aufnahme der Pattern-Wechsel live (Play+REC) und schrittweise (Takt für Takt) | ja | **nein**, Eintrag im Song-Editor | ≠ |
| **Reglerbewegungen aufnehmen und abspielen (Automation)** | praktisch alle Regler | **nein** | ✖ |
| Punch in/out, „Copy touched controls to Loop/Song“, „Initialize Song from Pattern mode“ | ja | nein | ✖ |
| Loop über Songteil | ja | ja | ✔ |
| Ende des Songs mit stillen Takten | nötig, Song läuft immer bis 999 | feste Songlänge | ≠ |
| Export als Audio (AIFF/WAV) | Menüpunkt | WAV, maximal 8 Takte | ~ |

## 7. Sonstiges (Menüs, Peripherie)

- Tastaturbedienung, MIDI-Fernsteuerung, MIDI-Clock/ReWire: fehlen; auf dem Handy nicht sinnvoll bzw. nicht vorgesehen.
- Mods (Klangsätze austauschen): fehlen.

## Was am meisten ausmacht

1. **REC / Song-Automation** (Abschnitt 1 und 6): die größte Lücke. Bei ReBirth ist das der Weg, einen Song zu bauen.
2. **Pitch Mode** (Abschnitt 3): unser Verhalten weicht von dem Dokumentierten ab, ebenso ein falsch benannter „Time Mode“.
3. **PCF und Comp nur an einem Rack** (Abschnitt 5): wir lassen mehr zu als das Original.
4. **Pattern-Funktionen** Cut/Paste, Shift, Random, Alter, Transpose (Abschnitt 2).
5. **Shuffle je Rack**, **Rewind/Vorlauf um 10 Takte**, **Stop-Verhalten**, **Tempo 20–500**, **Delay bis 32 Schritte**, **Songlänge 999**.
6. Sound-Details (Drum-Parameter je Klang, PCF-Muster 34 statt 24, Slide-Sonderfälle) sind nicht auf Gleichheit geprüft.
