# Vergleich: RH-338 gegen ReBirth RB-338 v2.01

Referenz: Propellerhead ReBirth RB-338 v2.01, Operation Manual (Kapitel Transport, Pattern, Synth, Drums, Mixer, Effekte, Song). Gegenstand: Funktion, nicht das Aussehen.
Stand: 03.12.2026 (nach Paket 1–3). Gelesen: Handbuch; geprüft: Code der App und Host-Tests der Engine. Am Gerät bestätigt: Paket 1 und 2 (Transport, Pitch Mode, Tempo, Delay, PCF-Muster, PCF/Comp-Exklusivität, WAV EXP). **Paket 3 (REC-Automation, PATTERN EDIT, Auto-Repeat) ist nur im Host-Test und im CI-Build geprüft, nicht am Gerät.**

Legende: ✔ gleich · ✔? gleich laut Code und Host-Test, am Gerät noch nicht geprüft · ~ ähnlich oder vereinfacht · ✖ fehlt · ≠ abweichend

## 1. Transport

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Tempo | 20–500 bpm | 20–500 bpm; Zähler laufen beim Gedrückthalten weiter (✔?) | ✔ |
| Rewind / Vorlauf | je 10 Takte | je 10 Takte (nur im Song-Modus) | ✔ |
| Stop | Stop; im Stand: zum Loop-Start; nochmal: zum Songanfang (3 Klicks = Anfang) | ebenso | ✔ |
| Play im Song-Modus | „continue“ ab aktueller Position | ab aktueller Position | ✔ |
| Taktanzeige mit ± | ja | ja | ✔ |
| Loop ein/aus, Start, Länge | ja | ja | ✔ |
| Pattern-/Song-Modus | ja; im Pattern-Modus kein Vor-/Rücklauf, REC ohne Funktion | ja | ~ |
| **REC-Taste** | nimmt im Song-Modus Pattern-Wechsel und Reglerbewegungen auf (Automation) | ebenso; im Pattern-Modus Hinweis statt Funktion; WAV-Export jetzt über ≡ → WAV EXP | ✔? |
| Shuffle-Menge (global) | Regler links vom Tempo; Mitte ≈ „Triolen-Gefühl“ | globaler Regler, max. 0,34 | ✔ |
| MIDI-/Sync-Anzeige, MIDI-Clock | ja | nein | ✖ |

## 2. Pattern-Bereich je Rack

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| 32 Patterns (4 Bänke × 8) | ja | ja | ✔ |
| Pattern-Wechsel am nächsten Anfang | ja | ja (am Anfang des Rack-Durchlaufs) | ✔ |
| Schrittzahl 1–16 pro Rack | ja, sofort wirksam | ja | ✔ |
| Rack ein/aus (Pattern-Schalter) | ja | über Mute | ~ |
| **Shuffle je Rack ein/aus** | ja | Schalter SHUFFLE in ≡ › PATTERN EDIT je Rack (nicht im Rack selbst, wegen Layout-Freeze) | ✔? |
| Clear | ja | ja (CLR) | ✔ |
| Copy | Cut, Copy, Paste | COPY-Taste im Rack (Ziel-Pattern) plus CUT/COPY/PASTE und UNDO in ≡ → PATTERN EDIT | ✔? |
| Shift Pattern/Drum links/rechts | ja | ≡ → PATTERN EDIT: SHIFT ◀ ▶ (rotiert im Ring innerhalb der Pattern-Länge) | ✔? |
| Random (Pattern, Pitches, Accents, Drum) | ja | RANDOM für das ganze Muster eines Racks (eigene Verfahren, nicht die des Originals; Pitches, Accents, Slides und Drums gemeinsam) | ~ |
| Alter (Pattern, Pitches, Accents, Drum) | ja | ALTER ändert 2–4 Schritte (eigenes Verfahren) | ~ |
| Transpose ±12 | ja | TRANSP. −12, −1, +1, +12 (nur Bass) | ✔? |

## 3. Synth (Bass)

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Wellenform Saw/Square, Tune ±1 Oktave in Halbtönen, Cutoff, Reso, Env Mod, Decay, Accent | ja | ja (Tune ±12 Halbtöne) | ✔ |
| Pitch-Tasten setzen Tonhöhe | ja | ja | ✔ |
| **Pitch Mode** | nur: springt nach der Tonhöhe automatisch zum nächsten Schritt; aus = nie automatisch. Aus/an = zurück zu Schritt 1 | ebenso | ✔ |
| Note/Pause: eine Taste mit Anzeige | ja | ja (seit 947b597) | ✔ |
| Down / Up (Oktave), beide = keine | ja | ja | ✔ |
| Accent, Slide pro Schritt | ja | ja | ✔ |
| Slide von einer Pause aus gleitet in die nächste Note | ja | nicht geprüft | ? |
| Gleiche Tonhöhe + Slide = lange Note | ja | nicht geprüft | ? |
| Back / Step, Umlauf am Ende | ja | ja | ✔ |
| Step-Anzeige | ja | ja | ✔ |
| Tap-Aufnahme (Rhythmus antippen setzt nur Noten, nie Pausen) | ja (Tab-Taste) | ≡ › TAP REC: setzt im Pattern-Modus bei laufender Wiedergabe den nächstgelegenen 16tel-Schritt des Racks im Fokus (Bass: Note; Drums: gewählte Stimme bzw. Accent-Spur). Löschen mit Shift+Tab entfällt (dafür Schritt antippen) | ✔? |
| „Vintage Synth Sound“-Schalter | ja | ≡ › PATTERN EDIT › VINTAGE: Decay der Bass-Hüllkurve um ein Viertel kürzer (aus = ReBirth 2.0); im Projekt gespeichert, alte Songs ohne Angabe: aus. Der genaue Faktor des Originals ist nicht dokumentiert | ~ |

## 4. Drums

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| 808: 16 Klänge, 11 Slots, Alternativschalter (Tom/Conga, RS/Claves, CP/Maracas) | ja | ja (LC/MC/HC, CL, MA) | ✔ |
| Accent-Zeile, Accent-Pegel global | ja | ja | ✔ |
| OH/CH schließen einander | ja; 808: beide im selben Schritt = kurzes Open Hat; 909: beide = Open Hat | 808: CH würgt OH ab; Doppelschritt nicht geprüft | ~ |
| Parameter Level, Tune, Tone, Decay, Snappy (nur Snares), Attack (909-Bassdrum) | ja | ja (Zuordnung je Klang nicht einzeln geprüft) | ~ |
| 909: Flam-Taste und Flam-Regler | ja | ja | ✔ |
| Schalter der Alternativklänge Teil der Song-Automation | ja | ja (LC/LT, MC/MT, HC/HT, CL/RS, MA/CP, auch in INIT SONG/LOOP und COPY TOUCHED) | ✔? |
| Tap-Aufnahme per Tastatur, Löschen mit Shift+Tab | ja | TAP REC (siehe Synth); Löschen nicht | ~ |

## 5. Mixer und Effekte

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Fader, Pan, Delay-Menge, Mute, Pegelanzeige je Rack | ja | ja (zusätzlich Solo) | ✔ |
| Reihenfolge Dist → PCF → Comp, Delay danach als Send | ja | ja | ✔ |
| **PCF: nur ein Rack zur Zeit** | ja | ja (Einschalten an einem Rack schaltet es an den anderen aus) | ✔ |
| **Comp: nur ein Rack oder Master** | ja | ja | ✔ |
| Dist: beliebig viele Racks, ein gemeinsamer Regler | ja | ja | ✔ |
| PCF-Muster | **54 feste Muster** (0–45 und 47–54, 16tel und 32tel, Längen bis 28) | 54 Muster mit denselben Nummern. **Selbst gebaut nach der Textbeschreibung** (Rhythmen, Sweeps, 32tel-Muster); die Diagramme des Originals fehlen im PDF | ~ |
| PCF: Modus LP/BP, Freq, Q, Amount, Decay | ja | ja (vier Fader: FREQ, Q, AMT, DEC; kein Mix mehr) | ✔ |
| Dist: Amount, Shape | ja | nicht einzeln geprüft | ? |
| Delay: Steps (16tel oder Achteltriolen), F.Back, Pan, an/aus | Länge bis 32 Triolen-Schritte | 1–32 Schritte (Pufferlänge begrenzt die Zeit bei sehr langsamem Tempo) | ✔ |
| Comp: Threshold, Ratio, Reduktionsanzeige | ja | ja | ✔ |
| Master-Fader, Master-Comp (Stereo) | ja | ja | ✔ |
| Mute nicht in der Song-Automation | ja | ja | ✔? |

## 6. Song

| Punkt | ReBirth | RH-338 | |
|---|---|---|---|
| Songlänge | bis 999 Takte | bis 999 Takte | ✔? |
| Pattern-Folge je Takt und Rack | ja | ja | ✔ |
| Aufnahme der Pattern-Wechsel live (Play+REC) und schrittweise (Takt für Takt) | ja | live: Play + REC, Wechsel gilt ab dem nächsten Taktanfang und bleibt gehalten; schrittweise über SONG EDIT › TAKT | ✔? |
| **Reglerbewegungen aufnehmen und abspielen (Automation)** | praktisch alle Regler | Bass-Regler, Drum-Regler, alle Effekt-Regler, Fader, Pan, Delay-Send; Raster 32tel; Alternativschalter nicht. Die Regler auf dem Bildschirm laufen beim Abspielen **nicht** sichtbar mit, der Klang folgt | ✔? |
| Punch in/out, „Copy touched controls to Loop/Song“, „Initialize Song from Pattern mode“ | ja | Einstanzen: Berühren eines Reglers bzw. Pattern-Tasters ersetzt dort die Aufnahme, Ende mit REC aus oder Stopp. „Initialize Song from Pattern mode“ (INIT SONG, zweimal tippen), „Initialize Loop from Pattern mode“ (INIT LOOP) und „Copy touched controls to Loop/Song“ (COPY TOUCHED) in ≡ › SONG EDIT (✔?) | ✔? |
| Loop über Songteil | ja | ja | ✔ |
| Ende des Songs mit stillen Takten | nötig, Song läuft immer bis 999 | feste Songlänge | ≠ |
| Export als Audio (AIFF/WAV) | Menüpunkt | WAV, maximal 8 Takte | ~ |

## 7. Sonstiges (Menüs, Peripherie)

- Tastaturbedienung, MIDI-Fernsteuerung, MIDI-Clock/ReWire: fehlen; auf dem Handy nicht sinnvoll bzw. nicht vorgesehen.
- Mods (Klangsätze austauschen): fehlen.

## Offen

1. Gerätetest von INIT LOOP, Alternativschaltern in der Automation, TAP REC und VINTAGE (Abschluss-Jam). Bestätigt am Gerät sind Paket 1 und 2, Paket 3, Shuffle je Rack, Songlänge 999, INIT SONG und COPY TOUCHED.
2. Regler auf dem Bildschirm laufen bei der Song-Wiedergabe mit, und die Pattern-Anzeige folgt dem Song (04.12.2026, Gerätetest offen); die Aktualisierung geschieht bei jedem Automationsereignis, nicht flüssig im 32tel-Raster.
3. Nicht umgesetzt: MIDI, Tastaturbedienung, Mods, Löschen per Shift+Tab beim Tippen.
4. Sound-Details (Drum-Parameter je Klang, Slide-Sonderfälle, Vintage-Faktor) nicht auf Gleichheit geprüft; PCF-Muster nach Textbeschreibung nachgebaut.
