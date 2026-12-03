package de.heinz.reheinz338

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Zentrale Gestaltungsdatei: ALLE Farben, Material-Verlaeufe, LED-Farben, Schriftgroessen,
 * Masse und Beschriftungen der Hardware-Oberflaeche stehen hier. Die Komponenten enthalten keine eigenen Farbwerte.
 */
enum class KnobStyle { SILVER, DARK, RED, BLACK, WHITE }

/** Eine Gehaeusezone (Rack, Leiste, Turm) mit ihren Flaechenfarben. */
class Zone(
    val top: Color,
    val bottom: Color,
    val label: Color,        // Beschriftung auf dieser Zone
    val tick: Color,         // Skalenstriche um die Regler
    val knob: KnobStyle,
    val keyTop: Color,       // Taster: oberer Verlauf
    val keyBottom: Color,    // Taster: unterer Verlauf
    val keyText: Color
)

object HW {
    // ---------------------------------------------------------------- Farben
    object C {
        // Holzwangen
        val woodBase = Color(0xFF5C3824)
        val woodShadow = Color(0xFF2E180C)
        val woodGrainLight = Color(0xFF6A412B)
        val woodGrainDark = Color(0xFF4B2C1B)
        // Stahlrahmen / Trennleisten
        val steelFrame = Color(0xFF23272C)
        val steelLight = Color(0xFF6E757E)
        val steelShadow = Color(0xFF0E1012)
        val appBackground = Color(0xFF15110E)
        // Titelbalken
        val patternTitle = Color(0xFFA83232)
        val mixTitle = Color(0xFF6E8A3A)
        val fxTitle = Color(0xFF2E75B6)
        val masterTitle = Color(0xFF8E9B3B)
        val drum2Head = Color(0xFFC85A2A)
        val titleText = Color(0xFFF2EEE4)
        // 7-Segment-LED
        val ledOn = Color(0xFFFF2A1A)
        val ledGlow = Color(0x55FF2A1A)
        val ledOff = Color(0xFF3A0F0A)
        val ledWell = Color(0xFF120505)
        // Status-LEDs
        val ledGreen = Color(0xFF58D26B)
        val ledAmber = Color(0xFFFFB020)
        val ledRed = Color(0xFFFF3B2A)
        val ledOffDark = Color(0xFF3A2A24)
        val playGreen = Color(0xFF68A838)
        val recRed = Color(0xFFD82828)
        // Tasten
        val keyLight = Color(0xFFD2D6DC)
        val keyDark = Color(0xFFA9AEB5)
        val keyActive = Color(0xFFD86038)   // aktive Bank
        val keyBorder = Color(0xFF3A3F45)
        // Klaviatur
        val pianoWell = Color(0xFF1C1F24)
        val pianoWhite = Color(0xFFEAECEF)
        val pianoBlack = Color(0xFF181A1E)
        val bassSilver = Color(0xFFCDD1D6)      // helle Seitenfelder / Funktionskasten (BASS)
        val bassGrayKey = Color(0xFF8A8F96)     // liegender grauer Rechteck-Taster
        val bassBlackField = Color(0xFF111316)  // schwarzes Feld / Querbalken
        val pianoActive = Color(0xFFFFB020)
        // Step-Taster Drum 1 (vier Farbgruppen)
        val d1Group = listOf(Color(0xFFE04826), Color(0xFFEE8A1E), Color(0xFFEAD328), Color(0xFFEFEFEF))
        val d1PadOff = Color(0xFF282A2E)
        // Step-Taster Drum 2
        val d2Pad = Color(0xFFBFC3C8)
        val d2PadLed = Color(0xFFD83228)
        val d2PadOn = Color(0xFFFFB347)
        val d2KeyBed = Color(0xFF26282C)        // vertieftes Tastenbett DRUM 2
        val d2KeyEdge = Color(0xFFEFF1F3)       // helle Oberkante der Tastenkappe
        val d2KeyShade = Color(0xFF8E9399)      // Schattenfase unten
        val padLed = Color(0xFFFFF4D0)
        val padPlayLift = 0.45f
        // Bass-Schritttaster
        val bassPadOff = Color(0xFF9EA4AB)
        val bassPadOn = Color(0xFFFFB020)
        val bassPadPlay = Color(0xFFFF3B2A)
        val selection = Color(0xFF1B1D20)
        // Regler
        val knobSilverTop = Color(0xFFB8BFC6)
        val knobSilverBottom = Color(0xFF7C838A)
        val knobDarkTop = Color(0xFF3C424A)
        val knobDarkBottom = Color(0xFF2C3036)
        val knobWhiteTop = Color(0xFFF2F4F7)
        val knobWhiteBottom = Color(0xFFC8CDD3)
        val drum1LabelBadgeBg = Color(0xFFE4DFC8)
        val drum1LabelBadgeText = Color(0xFF1E2024)
        val backlightPatternCore = Color(0xFFDDF0FF)
        val backlightPatternEdge = Color(0xFF5FA0DC)
        val backlightBankCore = Color(0xFFFF9A8A)
        val backlightBankEdge = Color(0xFF8E1E1E)
        val d2Pointer = Color(0xFFF08A24)      // oranger Zeigerstrich DRUM 2
        val slideSwitchCapTop = Color(0xFF3C4046)
        val slideSwitchCapBottom = Color(0xFF1C1E22)
        val slideSwitchBody = Color(0xFF22252A)
        val slideSwitchGroove = Color(0xFF555B64)
        val chassisBg = Color(0xFF1B1511)      // Fuellflaeche unter kompakten Racks
        val numberStrip = Color(0xFF181A1E)    // Ziffernleiste unter den Step-Tastern
        val d2BlockBar = Color(0xFF2E3034)
        val d2BlockTitle = Color(0xFFFF9A3C)
        val d1PadLed = Color(0xFFFF7A6A)
        val knobRedTop = Color(0xFFE04A3C)
        val knobRedBottom = Color(0xFFC83228)
        val knobBlackTop = Color(0xFF3A3A3C)
        val knobBlackBottom = Color(0xFF151516)
        val knobPointer = Color(0xFFFFFFFF)
        val knobPointerUnder = Color(0x99000000)
        val knobShadow = Color(0x66000000)
        // Fader
        val faderSlot = Color(0xFF14181C)
        val faderCap = Color(0xFFC9CED4)
        val faderCapLine = Color(0xFF30353B)
        // Pegel
        val meterBg = Color(0xFF100D0B)
        val meterGreen = Color(0xFF58D26B)
        val meterYellow = Color(0xFFE0B828)
        val meterRed = Color(0xFFFF3B2A)
        // PCF-Balken
        val pcfBar = Color(0xFFFFB020)
        val pcfBarBg = Color(0xFF2B2F35)
        // Plastik: Kanten, Schaechte, Maserung, Schrauben
        val bevelLight = Color(0x55FFFFFF)
        val bevelShadow = Color(0xCC000000)
        val shaft = Color(0xFF14161A)
        val plateBg = Color(0xFF1B1E22)       // Namensschild der Transportleiste
        val plateText = Color(0xFFC9CED4)
        val sysKeyBg = Color(0xFF15171A)      // schwarze Systemtasten
        val sysKeyEdge = Color(0xFF3A3F45)
        val wellFill = Color(0xFF1A1C20)
        val grainLight = Color(0x0EFFFFFF)
        val grainDark = Color(0x38000000)
        val screwTop = Color(0xFFB8BDC3)
        val screwBottom = Color(0xFF6A7078)
        val screwSlot = Color(0xFF22262A)
        // Dialoge / Zoom-Panel
        val scrim = Color(0xAA000000)
        val dialogText = Color(0xFFE8E4DA)
    }

    // ---------------------------------------------------------------- Zonen
    val Transport = Zone(Color(0xFF4A5058), Color(0xFF3D434A), Color(0xFFE8E4DA), Color(0xFFD0D4D8), KnobStyle.DARK,
        C.keyLight, C.keyDark, Color(0xFF1B1D20))
    val PatternCol = Zone(Color(0xFF5E646C), Color(0xFF50565E), Color(0xFFEEEAE2), Color(0xFFD0D4D8), KnobStyle.DARK,
        C.keyLight, C.keyDark, Color(0xFF1B1D20))
    val Bass = Zone(Color(0xFFD8DCE0), Color(0xFFC4C9CE), Color(0xFF1B1D20), Color(0xFF3A3F45), KnobStyle.DARK,
        Color(0xFFEEF0F2), Color(0xFFB9BEC4), Color(0xFF1B1D20))
    val Drum1 = Zone(Color(0xFF2E2A26), Color(0xFF25221E), Color(0xFFE6E2D6), Color(0xFFB8B2A2), KnobStyle.RED,
        Color(0xFF4A4D53), Color(0xFF34373C), Color(0xFFE6E2D6))
    val Drum2 = Zone(Color(0xFFCFCAC0), Color(0xFFBDB8AE), Color(0xFF2A2724), Color(0xFF4A4640), KnobStyle.BLACK,
        Color(0xFFE2DED4), Color(0xFFB0AB9F), Color(0xFF2A2724))
    val Mix = Zone(Color(0xFF4A5864), Color(0xFF3F4C57), Color(0xFFE8EDF0), Color(0xFFC8D0D6), KnobStyle.DARK,
        C.keyLight, C.keyDark, Color(0xFF1B1D20))
    val Fx = Zone(Color(0xFF4A5864), Color(0xFF3F4C57), Color(0xFFE8EDF0), Color(0xFFC8D0D6), KnobStyle.DARK,
        C.keyLight, C.keyDark, Color(0xFF1B1D20))

    // ---------------------------------------------------------------- Verlaeufe
    fun brushedBrush(z: Zone): Brush = Brush.verticalGradient(listOf(z.top, z.bottom))
    val woodBrush: Brush = Brush.horizontalGradient(listOf(C.woodShadow, C.woodBase, C.woodGrainLight, C.woodBase, C.woodShadow))
    fun keyBrush(z: Zone, pressed: Boolean = false): Brush =
        if (pressed) Brush.verticalGradient(listOf(z.keyBottom, z.keyTop)) else Brush.verticalGradient(listOf(z.keyTop, z.keyBottom))

    // ---------------------------------------------------------------- Beschriftungen
    object T {
        const val pattern = "PATTERN"
        const val bassA = "BASS A"
        const val bassB = "BASS B"
        const val drum1 = "DRUM 1"
        const val drum2 = "DRUM 2"
        const val mix = "MIX"
        const val master = "MASTER"
        const val pcf = "PCF"
        const val delay = "DELAY"
        const val dist = "DIST"
        const val comp = "COMP"
        val rackNames = listOf(bassA, bassB, drum1, drum2)
        val tabs = listOf(bassA, bassB, drum1, drum2, "FX")
        // Transport
        const val play = "PLAY"
        const val stop = "STOP"
        const val rew = "REW"
        const val ff = "FF"
        const val rec = "REC"
        const val tempo = "TEMPO"
        const val shuffle = "SHUFFLE"
        const val patternSong = "PATTERN / SONG"
        const val bar = "BAR"
        const val loop = "LOOP"
        const val song = "SONG"
        const val ptrn = "PTRN"
        const val start = "START"
        const val length = "LENGTH"
        const val setBar = "TAKT"
        const val set = "SET"
        const val songLen = "SONG"
        const val update = "UPD"
        const val wavExp = "WAV\nEXP"
        const val recNeedSong = "REC: nur im SONG-Modus / SONG mode only"
        const val patEdit = "PATTERN\nEDIT"
        const val initSong = "INIT\nSONG"
        const val copyTouched = "COPY\nTOUCHED"
        const val initLoop = "INIT\nLOOP"
        const val tapRec = "TAP\nREC"
        const val initSure = "SICHER?"
        const val songMenu = "SONG ▾"
        const val songEdit = "SONG\nEDIT"
        const val setMods = "SET /\nMODS"
        const val patternLong = "PATTERN"
        const val songModeLong = "SONG MODE"
        const val brand1 = "ReHeinz"
        const val brand2 = "RH-338"
        const val menu = "≡"
        const val wall = "WAND"
        const val focus = "FOKUS"
        const val close = "×"
        // Bass
        val bassKnobs = listOf("TUNE", "CUTOFF", "RESO", "ENV MOD", "DECAY", "ACCENT")
        const val waveform = "WAVEFORM"
        const val saw = "SAW"
        const val square = "SQR"
        const val editStep = "EDIT STEP"
        const val clear = "CLEAR"
        const val down = "DOWN"
        const val up = "UP"
        const val accent = "ACCENT"
        const val slide = "SLIDE"
        const val back = "BACK"
        const val step = "STEP"
        const val rest = "REST"
        // Drums
        val drum1Cols = listOf("AC", "BD", "SD", "LT", "MT", "HT", "RS", "CP", "CB", "CY", "OH", "CH")
        val drum2Cols = listOf("AC", "BD", "SD", "LT", "MT", "HT", "RS", "CP", "CH", "OH", "CC")
        val drumNames = listOf("BD", "SD", "LT", "MT", "HT", "RS", "CP", "CB", "CY", "OH", "CH")
        val drumLongNames = listOf("BASS", "SNARE", "LO TOM", "MID TOM", "HI TOM", "RIM", "CLAP", "COWBELL", "CYMBAL", "OPEN HAT", "CLOSED HAT")
        const val level = "LEVEL"
        const val tune = "TUNE"
        const val decay = "DECAY"
        const val acc = "AC"
        // Pattern-Spalte
        const val copy = "COPY"
        const val clr = "CLR"
        const val steps = "STEPS"
        // MIX
        const val pan = "PAN"
        const val delaySend = "DELAY"
        const val mute = "M"
        const val solo = "S"
        // FX
        val pcfFaders = listOf("FREQ", "Q", "AMT", "DEC")
        const val bp = "BP"
        const val lp = "LP"
        const val on = "ON"
        const val triplet = "TRIOLE"
        const val eighth = "ACHTEL"
        const val mode = "MODE"
        const val fback = "F.BACK"
        const val dpan = "PAN"
        const val amount = "AMOUNT"
        const val shape = "SHAPE"
        const val ratio = "RATIO"
        const val thres = "THRES"
        const val makeup = "MAKEUP"
        const val vol = "VOL"
        const val clip = "CLIP"
        const val grLabel = "GR dB"
    }

    // ---------------------------------------------------------------- Geometrie-Stellschrauben
    object G {
        const val wandScaleFactor = 1.0f    // Mass aller Wand-Elemente (WAND-Ansicht)
        const val zoomPanelScale = 1.0f     // Mass der Regler in den Zoom-Panels
        const val knobDiameterDp = 30f      // Regler im FOKUS Querformat
        const val stepPadHeightDp = 34f     // Schritt-Taster FOKUS Querformat
        const val fontScale = 1.0f          // Faktor auf alle Schriftgroessen
        const val bevelWidthDp = 1.5f         // Kantenbreite von Tastern und Gehaeuse
        const val zoomKnobDp = 44f          // Regler im Zoom-Panel (Bass, FX)
        const val zoomDrumKnobDp = 34f      // Regler im Drum-Zoom-Panel
        const val wallPatternDp = 128f      // Breite der Pattern-Spalte in der Wand
        const val wallMixDp = 110f          // Breite des MIX-Streifens in der Wand
        const val wallFxDp = 150f           // Breite des FX-Blocks in der Wand
        const val wallKnobDp = 20f          // Mini-Regler in der Wand
        const val pianoKeyCornerDp = 4f   // abgerundete untere Tastenecken
        const val pianoStemWidthDp = 6f     // Silber-Tastersteg auf jeder Klaviertaste
        const val slideSwitchWidthDp = 26f  // Laenge des Schiebeschalters (dp)
        const val slideSwitchGrooves = 4    // Riffeln auf dem Schieber
        const val drum1MiniKnobDp = 21f
        const val drum1SelectorDp = 38f     // 12-Positionen-Drehwahlschalter DRUM 1
        const val drum2MiniKnobDp = 20f
        const val drum2UnitDp = 27f         // Breite einer Poti-Zelle in DRUM 2 (Hochformat, scrollend)
        const val backlightOffsetX = 0.62f  // Gluehkern, Anteil der Breite
        const val backlightOffsetY = 0.65f  // Gluehkern, Anteil der Hoehe
        const val wallKeyTextSize = 7.5f    // Tastertext in den MIX-Streifen der Wand (sp)
        const val titleInsetDp = 14f        // Einzug der Titelbalken (Schrauben)
        const val railWidthDp = 84f         // Rack-Leiste im FOKUS Querformat
        const val silkscreenTextSize = 8f // Siebdruck-Beschriftung (sp)
        const val silkLetterSpacing = 0.8f  // Sperrung der Beschriftung (sp)
        const val silkLineDp = 0.8f         // Siebdruck-Trennlinien
        const val buttonInsetPadding = 2f   // Rand zwischen Taster und dunklem Schacht (dp)
        const val ledDotSize = 3.5f         // Status-LED-Punkt im Taster (dp)
        const val wellEdgeDp = 1f           // Kante der eingelassenen Wannen (dp)
        const val screwDp = 5.2f            // Durchmesser der Schlitzschrauben (dp)
        const val grainStepDp = 3f          // Abstand der Buerstenstruktur (dp)
        const val knobGloss = 0.35f         // Anteil Weiss im Metallglanz der Regler
        const val knobShadowDx = 2f         // Schlagschatten Regler (dp)
        const val knobShadowDy = 3f
    }

    // ---------------------------------------------------------------- Schriftgroessen (sp) und Masse
    object S {
        const val label = 8          // Reglerbeschriftung
        const val labelBig = 10f
        const val title = 10         // Titelbalken
        const val key = 9            // Tastertext
        const val keySmall = 8
        const val note = 8           // Notenname auf Schritt-Taster
        val knobLandscape: Dp = G.knobDiameterDp.dp
        val knobPortrait: Dp = 46.dp
        val ledSeg: Dp = 22.dp
        val ledSegBig: Dp = 28.dp
        val keyHeight: Dp = 22.dp
        val keyHeightPortrait: Dp = 36.dp
        val padLandscape: Dp = G.stepPadHeightDp.dp
        val padPortrait: Dp = 52.dp
        val pad2Landscape: Dp = 44.dp
        val pad2Portrait: Dp = 26.dp
        val numberStripHeight: Dp = 18.dp       // Ziffernleiste 1-16
        val pad1Height: Dp = 44.dp
        val titleBar: Dp = 14.dp
        val patternWidth: Dp = 104.dp
        val mixWidth: Dp = 100.dp
        val fxWidth: Dp = 200.dp
        val woodWidth: Dp = 10.dp
        val pianoLandscape: Dp = 46.dp
        val pianoPortrait: Dp = 70.dp
    }
}
