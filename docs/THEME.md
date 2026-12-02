# HardwareTheme.kt – Konstanten (alle Werte werden dort geändert)

## G – Geometrie und Skalierung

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
| railWidthDp | 84f | Rack-Leiste im FOKUS Querformat |

## S – Schriftgrößen (sp) und Maße (dp)

| Konstante | Wert |
|---|---|
| label | 8          // Reglerbeschriftung |
| labelBig | 10 |
| title | 10         // Titelbalken |
| key | 9            // Tastertext |
| keySmall | 8 |
| note | 8           // Notenname auf Schritt-Taster |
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

| Name | Wert |
|---|---|
| woodBase | #5C3824 (Alpha FF) |
| woodShadow | #2E180C (Alpha FF) |
| woodGrainLight | #6A412B (Alpha FF) |
| woodGrainDark | #4B2C1B (Alpha FF) |
| steelFrame | #23272C (Alpha FF) |
| steelLight | #6E757E (Alpha FF) |
| steelShadow | #0E1012 (Alpha FF) |
| appBackground | #15110E (Alpha FF) |
| patternTitle | #8E2F3A (Alpha FF) |
| mixTitle | #6E8A3A (Alpha FF) |
| fxTitle | #2E6A8A (Alpha FF) |
| masterTitle | #8A7A2C (Alpha FF) |
| drum2Head | #C85A2A (Alpha FF) |
| titleText | #F2EEE4 (Alpha FF) |
| ledOn | #FF2A1A (Alpha FF) |
| ledGlow | #FF2A1A (Alpha 55) |
| ledOff | #3A0F0A (Alpha FF) |
| ledWell | #120505 (Alpha FF) |
| ledGreen | #58D26B (Alpha FF) |
| ledAmber | #FFB020 (Alpha FF) |
| ledRed | #FF3B2A (Alpha FF) |
| ledOffDark | #3A2A24 (Alpha FF) |
| playGreen | #68A838 (Alpha FF) |
| recRed | #D82828 (Alpha FF) |
| keyLight | #D2D6DC (Alpha FF) |
| keyDark | #A9AEB5 (Alpha FF) |
| keyActive | #D86038 (Alpha FF) |
| keyBorder | #3A3F45 (Alpha FF) |
| pianoWell | #1C1F24 (Alpha FF) |
| pianoWhite | #EAECEF (Alpha FF) |
| pianoBlack | #181A1E (Alpha FF) |
| pianoActive | #FFB020 (Alpha FF) |
| d1PadOff | #3A3C41 (Alpha FF) |
| d2Pad | #C2BCB0 (Alpha FF) |
| d2PadLed | #D83228 (Alpha FF) |
| bassPadOff | #9EA4AB (Alpha FF) |
| bassPadOn | #FFB020 (Alpha FF) |
| bassPadPlay | #FF3B2A (Alpha FF) |
| selection | #1B1D20 (Alpha FF) |
| knobSilverTop | #B8BFC6 (Alpha FF) |
| knobSilverBottom | #7C838A (Alpha FF) |
| knobDarkTop | #3C424A (Alpha FF) |
| knobDarkBottom | #2C3036 (Alpha FF) |
| knobRedTop | #E04A3C (Alpha FF) |
| knobRedBottom | #C83228 (Alpha FF) |
| knobBlackTop | #3A3A3C (Alpha FF) |
| knobBlackBottom | #151516 (Alpha FF) |
| knobPointer | #FFFFFF (Alpha FF) |
| knobPointerUnder | #000000 (Alpha 99) |
| knobShadow | #000000 (Alpha 66) |
| faderSlot | #14181C (Alpha FF) |
| faderCap | #C9CED4 (Alpha FF) |
| faderCapLine | #30353B (Alpha FF) |
| meterBg | #100D0B (Alpha FF) |
| meterGreen | #58D26B (Alpha FF) |
| meterYellow | #E0B828 (Alpha FF) |
| meterRed | #FF3B2A (Alpha FF) |
| pcfBar | #FFB020 (Alpha FF) |
| pcfBarBg | #2B2F35 (Alpha FF) |
| scrim | #000000 (Alpha AA) |
| dialogText | #E8E4DA (Alpha FF) |

## Zonen (Fläche oben/unten, Beschriftung, Skala, Reglerstil)

| Zone | oben | unten | Beschriftung | Skala | Regler |
|---|---|---|---|---|---|
| Transport | #4A5058 | #3D434A | #E8E4DA | #D0D4D8 | DARK |
| PatternCol | #5E646C | #50565E | #EEEAE2 | #D0D4D8 | DARK |
| Bass | #D8DCE0 | #C4C9CE | #1B1D20 | #3A3F45 | DARK |
| Drum1 | #26282C | #1E2024 | #E6E2D6 | #B8B2A2 | RED |
| Drum2 | #CFCAC0 | #BDB8AE | #2A2724 | #4A4640 | BLACK |
| Mix | #4A5864 | #3F4C57 | #E8EDF0 | #C8D0D6 | SILVER |
| Fx | #4A5864 | #3F4C57 | #E8EDF0 | #C8D0D6 | SILVER |
