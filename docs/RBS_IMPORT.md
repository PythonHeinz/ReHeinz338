# RBS-Import: Machbarkeit (ReBirth-Songs in ReHeinz laden)

Stand: 2026-12-04. Reine Untersuchung, kein App-Code geändert. Grundlage: die öffentliche
Formatbeschreibung „RBS 4.2" (Propellerhead, als `docs/RBS42.txt` im Projekt OpenRB-338 abgelegt)
und eine Auswertung von 5 186 Songs der Sammlung `pingw33n/rb-songs` mit einem eigenen
Python-Parser (nach der Beschreibung geschrieben, ohne GPL-Code zu übernehmen).

## Urteil

**Machbar, mit überschaubarem Aufwand.** Aufbau und Wertebereiche des Formats passen fast
1:1 auf die Struktur von ReHeinz. Der Klang bleibt ein anderer (siehe „Grenzen"), die Noten, Patterns,
Song-Ablauf und Regler-Automation lassen sich aber übernehmen.

## Format in Kürze

- IFF, big-endian. Oberste Kette `CAT RB40`: `HEAD` (256 B), `GLOB` (512), `USRI` (512),
  `CAT DEVL` (MIXR 64, DELY 8, PCF 12, DIST 8, COMP 8, `303 ` ×2 je 1097, `808 ` 6238, `909 ` 6239),
  `CAT TRKL` mit 9 `TRAK`-Spuren (Mixer, 303-1, 303-2, 808, 909, Delay, Dist, PCF, Kompressor).
- Je Gerät: Reglerwerte 0–127 und 32 Patterns à 16 Schritte. 303-Schritt: Ton 0–12, Flags
  Slide, Accent, Transpose hoch/runter, Note/Pause. 808: 12 An/Aus-Spuren je Schritt.
  909: 12 Spuren mit 0 aus / 1 an / 2 Accent / 3 Flam.
- Song = Automationsspuren: Ereignisse (Delta-Position MIDI-Stil, Controller-ID, Wert).
  Position in 32steln (32 je Takt), Pattern-Wechsel nur auf Taktgrenzen. Controller 1 je Gerät =
  Pattern-Nummer, übrige = Regler, Mixer, Effekte.
- `GLOB`: Pattern-/Songmodus, Loop, Tempo (BPM×1000), Shuffle 0–127, Mod-Name, Vintage-Flag.
- Ältere RBS-1.x-Songs haben ein anderes Format (nicht Teil dieser Untersuchung).

## Zuordnung auf ReHeinz

| RBS | ReHeinz | Bewertung |
|---|---|---|
| Tempo, Songmodus, Loop, Songlänge (bis 999 Takte) | `bpm`, `songMode`, `loop`, `kSongBars = 999` | 1:1 |
| 303 ×2: Pattern (32×16), Ton, Slide, Accent, Pause | `setPatBass` (packStep) | 1:1; Transpose hoch/runter → Oktave in der Tonhöhe auflösen |
| 303 Regler (Tune, Cutoff, Reso, EnvMod, Decay, Accent, Wellenform) | `P303_*` | 1:1 bis auf Kennlinie 0–127 → 0–1 (Kalibrierung) |
| 808 / 909 Patterns (12 Spuren) | `setPatDrum` | 1:1, 909-Accent/Flam passen |
| 808 / 909 Regler, Tom-/RS-/CP-Wähler | `DP_*`, `AK_ALT` | Wähler → Alt-Schalter (LC/MC/HC, CL, MA) |
| Mixer: Pegel, Pan, Delay-Send, Dist je Kanal | `gain`, `pan`, `dly`, `distSend` | 1:1 |
| Kompressor-/PCF-Zuordnung | `compSend`, `pcfSend` | 1:1 (je ein Gerät) |
| Delay (Steps, Triolen, Feedback, Pan), Dist, PCF, Komp | `FX_*` | 1:1, Kennlinien zu prüfen |
| Song-Automation (Position in 32steln) | `autoInsert`, `kGridPerBar = 32` | **gleiche Auflösung**, direkt übernehmbar |
| Vintage-Flag | `vintage` | 1:1 |
| Shuffle global + je Pattern | Shuffle global + je Rack | je Pattern geht verloren (Näherung: Rack-Schalter, wenn Mehrheit der Patterns an) |
| **Pattern-Länge 1–16 je Pattern** | `stepLen` je Rack, nicht je Pattern | **Lücke** (s. u.) |
| Mod (Drum-Samples, Look) | – | nicht vorhanden |

## Auswertung der Sammlung (5 186 lesbare Songs)

- 241 Dateien nicht als 4.x lesbar (vermutlich 1.x oder beschädigt).
- 5 169 Songmodus, 17 Patternmodus. Tempo 40–500, Median 140 BPM.
- Songlänge (letztes Ereignis): Median ≈ 225 Takte, 90 % bis 600 Takte; wenige Ausreißer mit
  ungültigen Positionen (ReBirth selbst verwirft Ereignisse ab Takt 1000).
- Rund 94 % der 303-Patterns haben 16 Schritte; 4 und 8 Schritte kommen noch häufig vor
  (je rund 10 000), alles andere selten.
- Rund 16 Mio. Automationsereignisse in 5 186 Songs, im Schnitt etwa 3 000 je Song (Mixer, 303, 808,
  909, Effekte). ReHeinz fasst `kMaxAuto = 16384` Ereignisse: reicht für die meisten Songs, sehr dichte
  Songs würden beim Import abgeschnitten (Hinweis im Import-Dialog, ggf. Grenze erhöhen).
- Mod: 1 849 Songs „Standard ReBirth", der Rest nennt andere Mods (Pitch Black Edition,
  Massen's MSM, Orbit, AXIOM …) mit eigenen Drum-Samples; die klingen in ReHeinz zwangsläufig anders.

## Lücken und Grenzen

1. **Pattern-Länge je Pattern.** Kürzere Patterns (4, 8, 12 …) laufen in ReBirth über die
   Taktgrenzen weiter. ReHeinz hat nur eine Länge je Rack. Näherung: Länge 1, 2, 4, 8 durch
   Wiederholen auf 16 auffüllen (verlustfrei); 3, 5, 6, 7, 9–15 nicht exakt darstellbar.
   Sauber lösbar nur mit einer Engine-Änderung (Länge je Pattern), die das Fundament berührt.
2. **Shuffle je Pattern** nur genähert (s. o.).
3. **Klang.** Auch bei korrekt geladenen Noten klingt es anders als im Original (eigene
   Synthese, Drums nicht sample-basiert, Mods fehlen). Der Import überträgt die Musik, nicht den Klang.
4. **Regler-Kennlinien** 0–127 → ReHeinz-Bereich sind nicht dokumentiert; Startwert linear, Feinabgleich
   gehört zur später zurückgestellten Klangarbeit.
5. Songs, die die Spec verletzen (Pattern-Länge 0, Töne > 12, Positionen ≥ 1000 Takte): beim Import
   verwerfen bzw. begrenzen, wie es ReBirth selbst tut.

## Rechtliches

- Das Dateiformat ist öffentlich beschrieben; einen eigenen Leser dafür zu schreiben ist unkritisch.
- OpenRB-338 steht unter GPL-3.0: **keinen Code von dort übernehmen**, nur die Beschreibung nutzen
  (sonst müsste ReHeinz ebenfalls GPL werden).
- Die Songs der Sammlung sind Werke ihrer Autoren, die Sammlung nennt keine Lizenz: **nicht in die App
  oder das Repo packen.** Der Nutzer lädt eigene `.rbs`-Dateien über die Dateiauswahl.

## Umsetzungsplan (wenn gewünscht)

1. Kotlin-Leser `RbsReader.kt` (rund 200 Zeilen, nach `docs`-Parser-Vorbild), Ausgabe im vorhandenen
   Projekt-JSON-Format (`Project.snapshot`/`load`), damit kein neuer Ladeweg in der Engine entsteht.
2. Eintrag „RBS LADEN" in ≡ › SET / MODS mit Dateiauswahl (Storage Access Framework), Meldung mit
   Hinweisen („3 Patterns mit Länge 12 genähert …").
3. Tests: Parser gegen 3–4 selbst erzeugte Mini-RBS-Dateien (keine fremden Songs im Repo),
   Round-trip über die Engine.
4. Optional später: Engine-Änderung „Länge je Pattern" und „Shuffle je Pattern" (Fundament, nur ein Strang zur Zeit).

Geschätzter Aufwand ohne Engine-Änderung: eine Sitzung. Der Import selbst braucht keine
UI-Layoutänderung (UI-Freeze bleibt), nur einen Menüeintrag im bestehenden Dialog.

Referenz-Parser: nicht im Repo (Wegwerf-Skript, Format steht oben).
