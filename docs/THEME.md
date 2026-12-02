# HardwareTheme.kt – Konstanten


## G (Geometrie)

| Name | Wert | Hinweis |
|---|---|---|
| wandScaleFactor | `1.0f` | Mass aller Wand-Elemente (WAND-Ansicht) |
| zoomPanelScale | `1.0f` | Mass der Regler in den Zoom-Panels |
| knobDiameterDp | `30f` | Regler im FOKUS Querformat |
| stepPadHeightDp | `34f` | Schritt-Taster FOKUS Querformat |
| fontScale | `1.0f` | Faktor auf alle Schriftgroessen |
| bevelWidthDp | `1.5f` | Kantenbreite von Tastern und Gehaeuse |
| zoomKnobDp | `44f` | Regler im Zoom-Panel (Bass, FX) |
| zoomDrumKnobDp | `34f` | Regler im Drum-Zoom-Panel |
| wallPatternDp | `128f` | Breite der Pattern-Spalte in der Wand |
| wallMixDp | `110f` | Breite des MIX-Streifens in der Wand |
| wallFxDp | `150f` | Breite des FX-Blocks in der Wand |
| wallKnobDp | `20f` | Mini-Regler in der Wand |
| pianoKeyCornerDp | `4f` | abgerundete untere Tastenecken |
| pianoStemWidthDp | `6f` | Silber-Tastersteg auf jeder Klaviertaste |
| slideSwitchWidthDp | `26f` | Laenge des Schiebeschalters (dp) |
| slideSwitchGrooves | `4` | Riffeln auf dem Schieber |
| drum1MiniKnobDp | `18f` |  |
| drum1SelectorDp | `38f` | 12-Positionen-Drehwahlschalter DRUM 1 |
| drum2MiniKnobDp | `16f` |  |
| backlightOffsetX | `0.62f` | Gluehkern, Anteil der Breite |
| backlightOffsetY | `0.65f` | Gluehkern, Anteil der Hoehe |
| wallKeyTextSize | `7.5f` | Tastertext in den MIX-Streifen der Wand (sp) |
| titleInsetDp | `14f` | Einzug der Titelbalken (Schrauben) |
| railWidthDp | `84f` | Rack-Leiste im FOKUS Querformat |
| silkscreenTextSize | `8.5f` | Siebdruck-Beschriftung (sp) |
| silkLetterSpacing | `0.8f` | Sperrung der Beschriftung (sp) |
| silkLineDp | `0.8f` | Siebdruck-Trennlinien |
| buttonInsetPadding | `2f` | Rand zwischen Taster und dunklem Schacht (dp) |
| ledDotSize | `3.5f` | Status-LED-Punkt im Taster (dp) |
| wellEdgeDp | `1f` | Kante der eingelassenen Wannen (dp) |
| screwDp | `5.2f` | Durchmesser der Schlitzschrauben (dp) |
| grainStepDp | `3f` | Abstand der Buerstenstruktur (dp) |
| knobGloss | `0.35f` | Anteil Weiss im Metallglanz der Regler |
| knobShadowDx | `2f` | Schlagschatten Regler (dp) |
| knobShadowDy | `3f` |  |

## S (Schrift/Maße)

| Name | Wert | Hinweis |
|---|---|---|
| label | `8` | Reglerbeschriftung |
| labelBig | `10f` |  |
| title | `10` | Titelbalken |
| key | `9` | Tastertext |
| keySmall | `8` |  |
| note | `8` | Notenname auf Schritt-Taster |
| knobLandscape | `G.knobDiameterDp.dp` |  |
| knobPortrait | `46.dp` |  |
| ledSeg | `22.dp` |  |
| ledSegBig | `28.dp` |  |
| keyHeight | `22.dp` |  |
| keyHeightPortrait | `36.dp` |  |
| padLandscape | `G.stepPadHeightDp.dp` |  |
| padPortrait | `52.dp` |  |
| pad2Landscape | `46.dp` |  |
| titleBar | `14.dp` |  |
| patternWidth | `104.dp` |  |
| mixWidth | `100.dp` |  |
| fxWidth | `200.dp` |  |
| woodWidth | `10.dp` |  |
| pianoLandscape | `46.dp` |  |
| pianoPortrait | `70.dp` |  |

## C (Farben)

| Name | Wert | Hinweis |
|---|---|---|
| woodBase | `Color(0xFF5C3824)` |  |
| woodShadow | `Color(0xFF2E180C)` |  |
| woodGrainLight | `Color(0xFF6A412B)` |  |
| woodGrainDark | `Color(0xFF4B2C1B)` | Stahlrahmen / Trennleisten |
| steelFrame | `Color(0xFF23272C)` |  |
| steelLight | `Color(0xFF6E757E)` |  |
| steelShadow | `Color(0xFF0E1012)` |  |
| appBackground | `Color(0xFF15110E)` | Titelbalken |
| patternTitle | `Color(0xFFA83232)` |  |
| mixTitle | `Color(0xFF6E8A3A)` |  |
| fxTitle | `Color(0xFF2E6A8A)` |  |
| masterTitle | `Color(0xFF8A7A2C)` |  |
| drum2Head | `Color(0xFFC85A2A)` |  |
| titleText | `Color(0xFFF2EEE4)` | 7-Segment-LED |
| ledOn | `Color(0xFFFF2A1A)` |  |
| ledGlow | `Color(0x55FF2A1A)` |  |
| ledOff | `Color(0xFF3A0F0A)` |  |
| ledWell | `Color(0xFF120505)` | Status-LEDs |
| ledGreen | `Color(0xFF58D26B)` |  |
| ledAmber | `Color(0xFFFFB020)` |  |
| ledRed | `Color(0xFFFF3B2A)` |  |
| ledOffDark | `Color(0xFF3A2A24)` |  |
| playGreen | `Color(0xFF68A838)` |  |
| recRed | `Color(0xFFD82828)` | Tasten |
| keyLight | `Color(0xFFD2D6DC)` |  |
| keyDark | `Color(0xFFA9AEB5)` |  |
| keyActive | `Color(0xFFD86038)` | aktive Bank |
| keyBorder | `Color(0xFF3A3F45)` | Klaviatur |
| pianoWell | `Color(0xFF1C1F24)` |  |
| pianoWhite | `Color(0xFFEAECEF)` |  |
| pianoBlack | `Color(0xFF181A1E)` |  |
| pianoActive | `Color(0xFFFFB020)` | Step-Taster Drum 1 (vier Farbgruppen) |
| d1Group | `listOf(Color(0xFFC83228), Color(0xFFD86820), Color(0xFFE0B828), Color(0xFFE6E2D6))` |  |
| d1PadOff | `Color(0xFF282A2E)` | Step-Taster Drum 2 |
| d2Pad | `Color(0xFFC2BCB0)` |  |
| d2PadLed | `Color(0xFFD83228)` |  |
| d2PadOn | `Color(0xFFFFB347)` |  |
| padLed | `Color(0xFFFFF4D0)` |  |
| padPlayLift | `0.45f` | Bass-Schritttaster |
| bassPadOff | `Color(0xFF9EA4AB)` |  |
| bassPadOn | `Color(0xFFFFB020)` |  |
| bassPadPlay | `Color(0xFFFF3B2A)` |  |
| selection | `Color(0xFF1B1D20)` | Regler |
| knobSilverTop | `Color(0xFFB8BFC6)` |  |
| knobSilverBottom | `Color(0xFF7C838A)` |  |
| knobDarkTop | `Color(0xFF3C424A)` |  |
| knobDarkBottom | `Color(0xFF2C3036)` |  |
| knobWhiteTop | `Color(0xFFF2F4F7)` |  |
| knobWhiteBottom | `Color(0xFFC8CDD3)` |  |
| drum1LabelBadgeBg | `Color(0xFFDCD6C2)` |  |
| drum1LabelBadgeText | `Color(0xFF1E2024)` |  |
| backlightPatternCore | `Color(0xFFFFFFFF)` |  |
| backlightPatternEdge | `Color(0xFF9AB4CC)` |  |
| backlightBankCore | `Color(0xFFFF9A8A)` |  |
| backlightBankEdge | `Color(0xFF8E1E1E)` |  |
| slideSwitchBody | `Color(0xFF22252A)` |  |
| slideSwitchGroove | `Color(0xFF555B64)` |  |
| knobRedTop | `Color(0xFFE04A3C)` |  |
| knobRedBottom | `Color(0xFFC83228)` |  |
| knobBlackTop | `Color(0xFF3A3A3C)` |  |
| knobBlackBottom | `Color(0xFF151516)` |  |
| knobPointer | `Color(0xFFFFFFFF)` |  |
| knobPointerUnder | `Color(0x99000000)` |  |
| knobShadow | `Color(0x66000000)` | Fader |
| faderSlot | `Color(0xFF14181C)` |  |
| faderCap | `Color(0xFFC9CED4)` |  |
| faderCapLine | `Color(0xFF30353B)` | Pegel |
| meterBg | `Color(0xFF100D0B)` |  |
| meterGreen | `Color(0xFF58D26B)` |  |
| meterYellow | `Color(0xFFE0B828)` |  |
| meterRed | `Color(0xFFFF3B2A)` | PCF-Balken |
| pcfBar | `Color(0xFFFFB020)` |  |
| pcfBarBg | `Color(0xFF2B2F35)` | Plastik: Kanten, Schaechte, Maserung, Schrauben |
| bevelLight | `Color(0x55FFFFFF)` |  |
| bevelShadow | `Color(0xCC000000)` |  |
| shaft | `Color(0xFF14161A)` |  |
| wellFill | `Color(0xFF1A1C20)` |  |
| grainLight | `Color(0x0EFFFFFF)` |  |
| grainDark | `Color(0x38000000)` |  |
| screwTop | `Color(0xFFB8BDC3)` |  |
| screwBottom | `Color(0xFF6A7078)` |  |
| screwSlot | `Color(0xFF22262A)` | Dialoge / Zoom-Panel |
| scrim | `Color(0xAA000000)` |  |
| dialogText | `Color(0xFFE8E4DA)` |  |
