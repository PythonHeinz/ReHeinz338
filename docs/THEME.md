# HardwareTheme.kt – Konstanten (alle Werte werden dort geändert)

## G – Geometrie, Skalierung, Plastik

| Konstante | Wert | Wirkung |
|---|---|---|
| wandScaleFactor | 1.0f | Mass aller Wand-Elemente (WAND-Ansicht) |
| zoomPanelScale | 1.0f | Mass der Regler in den Zoom-Panels |
| knobDiameterDp | 30f | Regler im FOKUS Querformat |
| stepPadHeightDp | 34f | Schritt-Taster FOKUS Querformat |
| fontScale | 1.0f | Faktor auf alle Schriftgroessen |
| bevelWidthDp | 1f | Kantenbreite von Tastern und Gehaeuse |
| zoomKnobDp | 44f | Regler im Zoom-Panel (Bass, FX) |
| zoomDrumKnobDp | 34f | Regler im Drum-Zoom-Panel |
| wallPatternDp | 128f | Breite der Pattern-Spalte in der Wand |
| wallMixDp | 100f | Breite des MIX-Streifens in der Wand |
| wallFxDp | 150f | Breite des FX-Blocks in der Wand |
| wallKnobDp | 20f | Mini-Regler in der Wand |
| titleInsetDp | 14f | Einzug der Titelbalken (Schrauben) |
| railWidthDp | 84f | Rack-Leiste im FOKUS Querformat |
| silkscreenTextSize | 8.5f | Siebdruck-Beschriftung (sp) |
| silkLetterSpacing | 0.5f | Sperrung der Beschriftung (sp) |
| silkLineDp | 0.8f | Siebdruck-Trennlinien |
| buttonInsetPadding | 2f | Rand zwischen Taster und dunklem Schacht (dp) |
| ledDotSize | 3.5f | Status-LED-Punkt im Taster (dp) |
| wellEdgeDp | 1f | Kante der eingelassenen Wannen (dp) |
| screwDp | 5.2f | Durchmesser der Schlitzschrauben (dp) |
| grainStepDp | 3f | Abstand der Buerstenstruktur (dp) |
| knobGloss | 0.35f | Anteil Weiss im Metallglanz der Regler |
| knobShadowDx | 2f | Schlagschatten Regler (dp) |

## S – Schrift (sp) und Maße (dp)

| Konstante | Wert |
|---|---|
| label | 8 |
| labelBig | 10f |
| title | 10 |
| key | 9 |
| keySmall | 8 |
| note | 8 |
| knobLandscape | G.knobDiameterDp.dp |
| knobPortrait | 46.dp |
| ledSeg | 22.dp |
| ledSegBig | 28.dp |
| keyHeight | 22.dp |
| keyHeightPortrait | 36.dp |
| padLandscape | G.stepPadHeightDp.dp |
| padPortrait | 44.dp |
| titleBar | 14.dp |
| patternWidth | 104.dp |
| mixWidth | 100.dp |
| fxWidth | 200.dp |
| woodWidth | 10.dp |
| pianoLandscape | 46.dp |
| pianoPortrait | 70.dp |

## C – Farben

| Name | Wert (RRGGBB, Alpha) |
|---|---|
| woodBase | #5C3824 (A FF) |
| woodShadow | #2E180C (A FF) |
| woodGrainLight | #6A412B (A FF) |
| woodGrainDark | #4B2C1B (A FF) |
| steelFrame | #23272C (A FF) |
| steelLight | #6E757E (A FF) |
| steelShadow | #0E1012 (A FF) |
| appBackground | #15110E (A FF) |
| patternTitle | #8E2F3A (A FF) |
| mixTitle | #6E8A3A (A FF) |
| fxTitle | #2E6A8A (A FF) |
| masterTitle | #8A7A2C (A FF) |
| drum2Head | #C85A2A (A FF) |
| titleText | #F2EEE4 (A FF) |
| ledOn | #FF2A1A (A FF) |
| ledGlow | #FF2A1A (A 55) |
| ledOff | #3A0F0A (A FF) |
| ledWell | #120505 (A FF) |
| ledGreen | #58D26B (A FF) |
| ledAmber | #FFB020 (A FF) |
| ledRed | #FF3B2A (A FF) |
| ledOffDark | #3A2A24 (A FF) |
| playGreen | #68A838 (A FF) |
| recRed | #D82828 (A FF) |
| keyLight | #D2D6DC (A FF) |
| keyDark | #A9AEB5 (A FF) |
| keyActive | #D86038 (A FF) |
| keyBorder | #3A3F45 (A FF) |
| pianoWell | #1C1F24 (A FF) |
| pianoWhite | #EAECEF (A FF) |
| pianoBlack | #181A1E (A FF) |
| pianoActive | #FFB020 (A FF) |
| d1PadOff | #3A3C41 (A FF) |
| d2Pad | #C2BCB0 (A FF) |
| d2PadLed | #D83228 (A FF) |
| d2PadOn | #FFB347 (A FF) |
| padLed | #FFF4D0 (A FF) |
| bassPadOff | #9EA4AB (A FF) |
| bassPadOn | #FFB020 (A FF) |
| bassPadPlay | #FF3B2A (A FF) |
| selection | #1B1D20 (A FF) |
| knobSilverTop | #B8BFC6 (A FF) |
| knobSilverBottom | #7C838A (A FF) |
| knobDarkTop | #3C424A (A FF) |
| knobDarkBottom | #2C3036 (A FF) |
| knobRedTop | #E04A3C (A FF) |
| knobRedBottom | #C83228 (A FF) |
| knobBlackTop | #3A3A3C (A FF) |
| knobBlackBottom | #151516 (A FF) |
| knobPointer | #FFFFFF (A FF) |
| knobPointerUnder | #000000 (A 99) |
| knobShadow | #000000 (A 66) |
| faderSlot | #14181C (A FF) |
| faderCap | #C9CED4 (A FF) |
| faderCapLine | #30353B (A FF) |
| meterBg | #100D0B (A FF) |
| meterGreen | #58D26B (A FF) |
| meterYellow | #E0B828 (A FF) |
| meterRed | #FF3B2A (A FF) |
| pcfBar | #FFB020 (A FF) |
| pcfBarBg | #2B2F35 (A FF) |
| bevelLight | #FFFFFF (A 55) |
| bevelShadow | #000000 (A CC) |
| shaft | #14161A (A FF) |
| wellFill | #1A1C20 (A FF) |
| grainLight | #FFFFFF (A 0E) |
| grainDark | #000000 (A 2A) |
| screwTop | #B8BDC3 (A FF) |
| screwBottom | #6A7078 (A FF) |
| screwSlot | #22262A (A FF) |
| scrim | #000000 (A AA) |
| dialogText | #E8E4DA (A FF) |

## Zonen

| Zone | oben | unten | Beschriftung | Skala | Regler |
|---|---|---|---|---|---|
| Transport | #4A5058 | #3D434A | #E8E4DA | #D0D4D8 | DARK |
| PatternCol | #5E646C | #50565E | #EEEAE2 | #D0D4D8 | DARK |
| Bass | #D8DCE0 | #C4C9CE | #1B1D20 | #3A3F45 | DARK |
| Drum1 | #26282C | #1E2024 | #E6E2D6 | #B8B2A2 | RED |
| Drum2 | #CFCAC0 | #BDB8AE | #2A2724 | #4A4640 | BLACK |
| Mix | #4A5864 | #3F4C57 | #E8EDF0 | #C8D0D6 | SILVER |
| Fx | #4A5864 | #3F4C57 | #E8EDF0 | #C8D0D6 | SILVER |
