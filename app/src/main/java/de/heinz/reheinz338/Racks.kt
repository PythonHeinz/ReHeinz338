package de.heinz.reheinz338

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Bereiche der Wand, die als Zoom-Panel geoeffnet werden koennen. */
enum class Zoom { BASS_A, BASS_B, DRUM_1, DRUM_2, FX }

/** Gemeinsamer Zustand der Oberflaeche. Aenderungen am Muster zaehlen 'rev' hoch, damit sich Anzeigen neu lesen. */
class Studio {
    var rev by mutableIntStateOf(0)
    var step by mutableIntStateOf(-1)
    val rackStep = mutableStateListOf(-1, -1, -1, -1)
    val chLevel = mutableStateListOf(0f, 0f, 0f, 0f)
    val fxLvl = mutableStateListOf(0f, 0f, 0f, 0f)   // Pegel nach PCF, DIST, COMP, DELAY
    var playing by mutableStateOf(false)
    var bpm by mutableFloatStateOf(124f)
    var shuffle by mutableFloatStateOf(0f)
    var meterL by mutableFloatStateOf(0f)
    var meterR by mutableFloatStateOf(0f)
    var gr by mutableFloatStateOf(0f)
    var bar by mutableIntStateOf(0)
    var songMode by mutableStateOf(false)
    var loopOn by mutableStateOf(false)
    var loopStart by mutableIntStateOf(0)
    var loopLen by mutableIntStateOf(4)
    var songLen by mutableIntStateOf(4)
    var autoTick by mutableIntStateOf(0)
    var lastAutoRev = -1
    val lastPat = IntArray(4) { -1 }
    var wall by mutableStateOf(false)          // Querformat: WAND statt FOKUS
    var zoom by mutableStateOf<Zoom?>(null)    // offenes Zoom-Panel der Wand
    var focus by mutableIntStateOf(0)          // 0..3 Racks, 4 FX
    var showSet by mutableStateOf(false)       // SET-Dialog (Projekt)
    var songEdit by mutableStateOf(false)      // SONG-EDIT-Feld (TAKT, Songlänge)
    var songOpen by mutableStateOf(false)      // Song/Loop-Zeile der Transportleiste
    var recOn by mutableStateOf(false)         // REC (Song-Automation) scharf
    var showEdit by mutableStateOf(false)      // Dialog PATTERN EDIT
    var editRack by mutableIntStateOf(0)       // Ziel-Rack der Muster-Werkzeuge
    val tapVoice = intArrayOf(-2, -2)          // gewaehlte Drum-Stimme je Maschine (-1 = Accent, -2 = noch unbekannt), fuer TAP REC
    fun bump() { rev++ }
    /** Liest 'rev', damit der aufrufende Composable bei Aenderungen neu gezeichnet wird. */
    fun track(): Int = rev
}

/** Masse je Ansicht. */
class Dim(val knob: Dp, val keyH: Dp, val seg: Dp, val pad: Dp, val whites: Int, val fader: Dp, val bars: Dp)

fun dimFor(portrait: Boolean) =
    if (portrait) Dim(HW.S.knobPortrait, HW.S.keyHeightPortrait, HW.S.ledSegBig, HW.S.padPortrait, 15, 110.dp, 70.dp)
    else Dim(HW.S.knobLandscape, HW.S.keyHeight, HW.S.ledSeg, HW.S.padLandscape, 15, 84.dp, 44.dp)

fun fxDim(portrait: Boolean) =
    if (portrait) Dim(36.dp, 30.dp, 24.dp, HW.S.padPortrait, 15, 62.dp, 44.dp)
    else Dim(28.dp, HW.S.keyHeight, HW.S.ledSeg, HW.S.padLandscape, 15, 56.dp, 40.dp)

fun zoomDim(knobScale: Float = 1f) =
    Dim((HW.G.zoomKnobDp * HW.G.zoomPanelScale * knobScale).dp, 28.dp, 24.dp, 30.dp, 15, 64.dp, 56.dp)

/** PATTERN-Spalte: Bank A-D, Pattern 1-8, CLR/COPY, Schrittzahl. Wechsel wirkt am Taktanfang. */
@Composable
fun PatternColumn(st: Studio, rack: Int, portrait: Boolean, modifier: Modifier) {
    st.track()
    val d = dimFor(portrait)
    val z = HW.PatternCol
    var copyMode by remember { mutableStateOf(false) }
    val sel = Native.selectedPattern(rack)
    val playing = Native.playingPattern(rack)
    val bank = sel / 8
    val len = Native.stepLen(rack)
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(HW.T.pattern, HW.C.patternTitle, inset = 3.dp, textSize = 8f, leading = { PowerKey(!Native.getMute(rack), 18.dp) { Native.setMute(rack, !Native.getMute(rack)); st.bump() } })
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HRow(4.dp) {
                SevenSeg("${"ABCD"[bank]}${sel % 8 + 1}", d.seg)
                Label(HW.T.rackNames[rack], z.label, HW.S.labelBig)
            }
            Silk(z)
            for (rowIdx in 0 until 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (k in 0 until 4) {
                        val n = rowIdx * 4 + k
                        val idx = bank * 8 + n
                        Btn("${n + 1}", sel == idx, z, Modifier.weight(1f), if (playing == idx && sel != idx) HW.C.ledGreen else HW.C.keyActive, d.keyH, glow = HW.C.backlightPatternCore to HW.C.backlightPatternEdge, glowText = HW.C.selection) {
                            if (copyMode) { Native.copyPattern(rack, idx); copyMode = false } else Native.selectPattern(rack, idx)
                            st.bump()
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (b in 0 until 4) Btn("ABCD"[b].toString(), bank == b, z, Modifier.weight(1f), h = d.keyH, glow = HW.C.backlightBankCore to HW.C.backlightBankEdge, glowText = HW.C.selection) { Native.selectPattern(rack, b * 8 + sel % 8); st.bump() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.clr, false, z, Modifier.weight(1f), h = d.keyH) { Native.clearPattern(rack); st.bump() }
                Btn(HW.T.copy, copyMode, z, Modifier.weight(1f), HW.C.ledRed, d.keyH) { copyMode = !copyMode }
            }
            Silk(z)
            Label(HW.T.steps, z.label)
            HRow(2.dp) {
                Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { Native.setStepLen(rack, len - 1); st.bump() }
                SevenSeg("%02d".format(len), d.seg)
                Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { Native.setStepLen(rack, len + 1); st.bump() }
            }
        }
    }
}

/** MIX-Streifen: Fader, Pan, Delay-Send, Mute, Solo, Routing zu DIST / PCF / COMP. Zustand wird immer aus der Engine gelesen. */
@Composable
fun MixStrip(st: Studio, ch: Int, portrait: Boolean, modifier: Modifier) {
    st.track()
    val d = dimFor(portrait)
    val z = HW.Mix
    val mute = Native.getMute(ch)
    val pcf = Native.getPcfSend(ch)
    val dist = Native.getDistSend(ch)
    val comp = Native.getCompSend(ch)
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Power-Taster = Kanal aktiv (leuchtet); Tippen schaltet den Kanal stumm
        TitleBar(HW.T.mix, HW.C.mixTitle, trailing = { Level3(st.chLevel[ch]) }, leading = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { PowerKey(!mute) { Native.setMute(ch, !mute); st.bump() }; SoloKey(Native.getSolo(ch)) { Native.setSolo(ch, !Native.getSolo(ch)); st.bump() } } })
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ScaleKnob(HW.T.pan, Native.getPan(ch), 0.5f, d.knob, z, "L", "R") { Native.setPan(ch, it) }
                Fader("", Native.getGain(ch), 0.8f, z, Modifier.height(d.fader)) { Native.setGain(ch, it) }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ScaleKnob(HW.T.delaySend, Native.getDelaySend(ch), 0f, d.knob, z, "0", "10") { Native.setDelaySend(ch, it) }
                Btn(HW.T.dist, dist, z, Modifier.fillMaxWidth(), HW.C.ledAmber, d.keyH) { Native.setDistSend(ch, !dist); st.bump() }
                Btn(HW.T.pcf, pcf, z, Modifier.fillMaxWidth(), HW.C.ledAmber, d.keyH) { Native.setPcfSend(ch, !pcf); st.bump() }   // nur ein Rack zur Zeit (Engine schaltet die anderen aus)
                Btn(HW.T.comp, comp, z, Modifier.fillMaxWidth(), HW.C.ledAmber, d.keyH) { Native.setCompSend(ch, !comp); st.bump() }   // nur ein Rack oder der Master
            }
        }
    }
}

/** Rack als durchgehende Frontplatte: PATTERN | Inhalt | MIX (Querformat) bzw. PATTERN und MIX oben, Inhalt darunter (Hochformat).
 *  Trennung nur ueber feine Linien, vier Schrauben in den Ecken. */
@Composable
fun RackFrame(st: Studio, rack: Int, portrait: Boolean, zone: Zone, name: String, nameColor: Color, titleTrailing: (@Composable RowScope.() -> Unit)? = null, chassisBelow: Boolean = false, showTitle: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m.zoneBg(zone), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (showTitle) TitleBar(name, nameColor, trailing = titleTrailing)
            Column((if (chassisBelow) Modifier else Modifier.weight(1f)).fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            if (chassisBelow) Box(Modifier.weight(1f).fillMaxWidth().background(HW.C.chassisBg))
        }
    }
    val frame = Modifier.fillMaxSize().background(HW.C.steelShadow).padding(1.dp).screws()
    if (portrait) {
        Column(frame) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                PatternColumn(st, rack, true, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(HW.C.steelShadow))
                MixStrip(st, rack, true, Modifier.weight(1f).fillMaxHeight())
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(HW.C.steelShadow))
            body(Modifier.fillMaxWidth().weight(1f))
        }
    } else {
        Row(frame) {
            PatternColumn(st, rack, false, Modifier.width(HW.S.patternWidth).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(HW.C.steelShadow))
            body(Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(HW.C.steelShadow))
            MixStrip(st, rack, false, Modifier.width(HW.S.mixWidth).fillMaxHeight())
        }
    }
}

/** 16 Schritt-Taster. padH == null: Zeilen teilen sich die Hoehe (nur in einer Column mit Hoehe nutzbar). */
@Composable
fun StepGrid(rows: Int, padH: Dp?, modifier: Modifier = Modifier, cell: @Composable RowScope.(Int) -> Unit) {
    val per = 16 / rows
    Column(modifier.well().padding(2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (r in 0 until rows) {
            val rm = if (padH != null) Modifier.height(padH) else Modifier.weight(1f)
            Row(rm.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (k in 0 until per) cell(r * per + k)
            }
        }
    }
}

@Composable
fun BassRack(st: Studio, b: Int, portrait: Boolean) {
    st.track()
    val d = dimFor(portrait)
    val z = HW.Bass
    val base = 36                       // Klaviatur C..C = 36..48
    var sel by remember { mutableIntStateOf(0) }
    var pitch by remember { mutableStateOf(true) }  // PITCH MODE (wie ReBirth): nur ob nach einer Tonhoehe automatisch zum naechsten Schritt gesprungen wird
    var pitchOffAt by remember { mutableLongStateOf(0L) }   // Zeitpunkt des Ausschaltens: Aus -> Ein kurz danach = zurueck zu Schritt 1
    val cursor = st.rackStep[b]
    val ed = if (st.playing && cursor >= 0) cursor else sel
    val cur = BassStep.unpack(Native.getBassStep(b, ed))
    fun octOf(n: Int) = if (n < base) -1 else if (n > base + 12) 1 else 0
    val oct = octOf(cur.note)
    fun put(n: BassStep) { Native.setBassStep(b, ed, n.pack()); st.bump() }
    fun next() { sel = (ed + 1) % 16 }
    fun setOct(target: Int) {
        put(cur.copy(note = (cur.note + 12 * (target - octOf(cur.note))).coerceIn(12, 96)))   // Down/Up gelten fuer Note und Pause gleich
    }
    val strip: (@Composable RowScope.() -> Unit)? = if (portrait) null else {
        {
            Row(Modifier.padding(end = 4.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (s in 0 until 16) {
                    val x = BassStep.unpack(Native.getBassStep(b, s))
                    Box(Modifier.size(width = 5.dp, height = 7.dp).background(
                        if (cursor == s) HW.C.ledAmber else if (x.gate) HW.C.titleText.copy(alpha = 0.55f) else HW.C.titleText.copy(alpha = 0.18f)))
                }
            }
        }
    }
    val side = 52.dp
    val line = z.label.copy(alpha = 0.3f)
    RackFrame(st, b, portrait, z, HW.T.rackNames[b], HW.C.steelFrame, strip, chassisBelow = true) {
        // Obere Leiste: drei Kaesten WAVEFORM | 6 Regler | EDIT STEP
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            BassWave(b, z)
            Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { BassKnobs(b, d.knob, z) }
            Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            Column(Modifier.width(side), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(HW.T.editStep, z.label, 6.2f)
                SevenSeg("%02d".format(ed + 1), d.seg)
            }
        }
        Silk(z)
        // Klaviatur-Modul im schwarzen Aussenrahmen: links PITCH MODE/CLEAR | 12 Tasten | rechts BACK/STEP
        Row(Modifier.fillMaxWidth().height(if (portrait) 115.dp else 105.dp).border(1.5.dp, HW.C.bassBlackField)) {
            Column(Modifier.width(side).fillMaxHeight()) {
                Column(Modifier.weight(1.25f).fillMaxWidth().background(HW.C.bassBlackField), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Text("PITCH", color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("MODE", color = Color.White, fontSize = 6.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Box(Modifier.size(11.dp).background(HW.C.ledWell, CircleShape), contentAlignment = Alignment.Center) { Box(Modifier.size(5.5.dp).background(if (pitch) HW.C.ledOn else HW.C.ledOff, CircleShape)) }
                    GrayKey(Modifier.width(30.dp).height(10.dp)) {
                        val now = System.currentTimeMillis()
                        if (pitch) { pitch = false; pitchOffAt = now }
                        else { pitch = true; if (now - pitchOffAt < 2000L) sel = 0 }   // Aus und gleich wieder Ein: zurueck zu Schritt 1 (EDIT STEP 01)
                    }
                }
                Column(Modifier.weight(0.85f).fillMaxWidth().background(HW.C.bassSilver), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(HW.T.clear, color = Color.Black, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    GrayKey(Modifier.width(30.dp).height(10.dp)) { Native.clearPattern(b); sel = 0; st.bump() }
                }
            }
            Box(Modifier.width(1.5.dp).fillMaxHeight().background(HW.C.bassBlackField))
            BassKeyboard(
                base, cur.note - 12 * octOf(cur.note), if (cur.accent) HW.C.ledRed else HW.C.ledAmber,
                listOf(oct < 0, oct > 0, cur.accent, cur.slide), listOf(HW.C.ledAmber, HW.C.ledAmber, HW.C.ledRed, HW.C.ledGreen),
                cur.gate, !cur.gate,
                Modifier.weight(1f).fillMaxHeight(),
                onNote = { n ->
                    // Wie ReBirth: die Taste setzt nur die Tonhoehe (Oktave, Accent, Slide, Note/Pause bleiben); PITCH MODE entscheidet nur ueber den Sprung zum naechsten Schritt
                    val nn = (n + 12 * oct).coerceIn(12, 96)
                    put(cur.copy(note = nn)); Native.previewBass(b, nn)
                    if (pitch) next()
                },
                onFn = { i ->
                    when (i) {
                        0 -> setOct(if (oct < 0) 0 else -1)
                        1 -> setOct(if (oct > 0) 0 else 1)
                        2 -> put(cur.copy(accent = !cur.accent))
                        else -> put(cur.copy(slide = !cur.slide))
                    }
                },
                onRest = { put(cur.copy(gate = !cur.gate)) }
            )
            Box(Modifier.width(1.5.dp).fillMaxHeight().background(HW.C.bassBlackField))
            Column(Modifier.width(side).fillMaxHeight().background(HW.C.bassSilver)) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(HW.T.back, color = Color.Black, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    GrayKey(Modifier.width(30.dp).height(10.dp)) { sel = (ed + 15) % 16 }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(HW.C.bassBlackField))
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Text(HW.T.step, color = Color.Black, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    GrayKey(Modifier.width(40.dp).height(20.dp)) { sel = (ed + 1) % 16 }
                }
            }
        }
    }
}

/** Flacher, liegender Taster: schwarzer Einbaurahmen, Metallflaeche, helle Oberkante. */
@Composable
fun GrayKey(modifier: Modifier, onClick: () -> Unit) {
    val s = RoundedCornerShape(2.dp)
    Box(modifier.background(HW.C.bassBlackField, s).padding(1.2.dp).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(HW.C.knobSilverTop, HW.C.knobSilverBottom)), RoundedCornerShape(1.5.dp)))
        Box(Modifier.align(Alignment.TopCenter).padding(top = 0.8.dp, start = 2.dp, end = 2.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.85f)))
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 0.5.dp, start = 1.dp, end = 1.dp).fillMaxWidth().height(2.dp).background(Color.Black.copy(alpha = 0.3f)))
    }
}

@Composable
fun BassWave(b: Int, z: Zone) {
    var sq by remember { mutableStateOf(Native.getBassParam(b, 5) > 0.5f) }
    Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideSwitch(sq, z, leftIcon = { WaveIcon(false, z.label) }, rightIcon = { WaveIcon(true, z.label) }) { sq = !sq; Native.setBassParam(b, 5, if (sq) 1f else 0f) }
        Label(HW.T.waveform, z.label)
    }
}

@Composable
fun BassKnobs(b: Int, knob: Dp, z: Zone) {
    LocalAutoTick.current   // Song-Automation: Werte neu lesen
    val ids = intArrayOf(6, 0, 1, 2, 3, 4)
    val defs = floatArrayOf(0.5f, 0.35f, 0.6f, 0.6f, 0.4f, 0.7f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until 6) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Knob(HW.T.bassKnobs[i], Native.getBassParam(b, ids[i]), defs[i], knob, z, labelSize = 6.9f) { Native.setBassParam(b, ids[i], it) }
        }
    }
}


@Composable
fun RackRail(st: Studio, modifier: Modifier) {
    st.track()
    val z = HW.Transport
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until 5) {
            val on = st.focus == i
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(2.dp)
                    .background(if (on) HW.C.keyActive else HW.C.keyBorder, androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                    .clickable { st.focus = i }.padding(3.dp),
                verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Label(HW.T.tabs[i], HW.C.titleText, HW.S.labelBig)
                if (i < 4) {
                    val sel = Native.selectedPattern(i)
                    val beat = st.playing && st.rackStep[i] >= 0 && st.rackStep[i] % 4 == 0
                    HRow(4.dp) {
                        Label("${"ABCD"[sel / 8]}${sel % 8 + 1}", HW.C.titleText, HW.S.labelBig)
                        Led(beat, HW.C.ledGreen, 7.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Btn(HW.T.mute, Native.getMute(i), z, Modifier.width(26.dp), HW.C.ledRed, 20.dp) { Native.setMute(i, !Native.getMute(i)); st.bump() }
                        Btn(HW.T.solo, Native.getSolo(i), z, Modifier.width(26.dp), HW.C.ledGreen, 20.dp) { Native.setSolo(i, !Native.getSolo(i)); st.bump() }
                    }
                }
            }
        }
    }
}

/** Gemeinsame Kopfzeile aller FX-Blocks: Titelbalken (mit LED), optional Ein/Aus. */
@Composable
private fun FxPanel(title: String, color: Color, powerId: Int?, rev: Int = 0, lvl: Float? = null, content: @Composable ColumnScope.() -> Unit) {
    val tick = LocalAutoTick.current   // Song-Automation: Inhalt neu lesen
    val z = HW.Fx
    var on by remember(rev) { mutableStateOf(powerId == null || Native.getFx(powerId) > 0.5f) }
    Column(Modifier.fillMaxWidth().zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(title, color, trailing = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) { if (powerId != null) { for (k in 0..2) Box(Modifier.size(2.dp, 8.dp).background(Color(0xFF14202C), RoundedCornerShape(1.dp))); Spacer(Modifier.width(3.dp)) }; if (lvl != null) Level3(if (on) lvl else 0f) } }, leading = if (powerId == null) null else ({ PowerKey(on, 34.dp, tall = true) { on = !on; Native.setFx(powerId, if (on) 1f else 0f) } }))
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            content()
        }
    }
}

@Composable
fun FxMaster(st: Studio, d: Dim) {
    st.track()
    val z = HW.Fx
    FxPanel(HW.T.master, HW.C.masterTitle, null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            VLedChain(st.meterL, z, 0)
            Fader("", Native.getFx(Fx.MASTER), 0.85f, z, Modifier.height(d.fader * 1.1f), ticks = true) { Native.setFx(Fx.MASTER, it) }
            VLedChain(st.meterR, z, 1)
        }
        val cOn = Native.getCompMaster()   // Master-Kompressor: Routing, nicht Ein/Aus der Einheit; schliesst die Racks aus
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Btn(HW.T.comp, cOn, z, Modifier.width(64.dp), HW.C.ledGreen, 22.dp) { Native.setCompMaster(!cOn); st.bump() }
        }
    }
}

@Composable
fun FxPcf(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.pcf, HW.C.fxTitle, Fx.PCF_ON, lvl = st.fxLvl[0]) {
        var pat by remember { mutableIntStateOf(Native.getPcfPattern()) }
        var num by remember { mutableIntStateOf(Native.pcfNumber()) }
        var lp by remember { mutableStateOf(Native.getFx(Fx.PCF_MODE) < 0.5f) }
        Row(verticalAlignment = Alignment.Top) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HRow(3.dp) {
            Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 53) % 54; Native.setPcfPattern(pat); num = Native.pcfNumber() }
            SevenSeg("%02d".format(num), d.seg)
            Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 1) % 54; Native.setPcfPattern(pat); num = Native.pcfNumber() }
            }
            Label(HW.T.pattern, z.label)
          }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RockerV(HW.T.bp, HW.T.lp, lp, z, Modifier.width(34.dp), d.keyH * 2) { lp = !lp; Native.setFx(Fx.PCF_MODE, if (lp) 0f else 1f) }
                Label(HW.T.mode, z.label)
            }
        }
        val ids = intArrayOf(Fx.PCF_FREQ, Fx.PCF_RESO, Fx.PCF_DEPTH, Fx.PCF_DECAY)
        val defs = floatArrayOf(0.5f, 0.4f, 0.5f, 0.4f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0 until 4) Fader(HW.T.pcfFaders[i], Native.getFx(ids[i]), defs[i], z, Modifier.height(d.fader), ticks = true) { Native.setFx(ids[i], it) }
        }
    }
}

@Composable
fun FxDelay(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.delay, HW.C.fxTitle, Fx.DLY_ON, lvl = st.fxLvl[3]) {
        var n by remember { mutableIntStateOf(Native.delaySteps()) }
        var trip by remember { mutableStateOf(Native.getFx(Fx.DLY_MODE) > 0.5f) }
        fun setSteps(v: Int) { n = v.coerceIn(1, 32); Native.setFx(Fx.DLY_TIME, (n - 1) / 31f) }
        Row(verticalAlignment = Alignment.Top) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HRow(3.dp) {
                    Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n - 1) }
                    SevenSeg("%02d".format(n), d.seg)
                    Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n + 1) }
                }
                Label(HW.T.steps, z.label)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RockerV("3", "\u266A", !trip, z, Modifier.width(34.dp), d.keyH * 2, topIcon = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(16.dp, 4.dp)) { val w = size.width; val c = if (trip) Color(0xFF10202A) else Color(0xFF9AA0A6); drawLine(c, Offset(0f, size.height), Offset(0f, 1f), 1.2f); drawLine(c, Offset(0f, 1f), Offset(w, 1f), 1.2f); drawLine(c, Offset(w, 1f), Offset(w, size.height), 1.2f) }
                        Text("3", color = if (trip) Color(0xFF10202A) else Color(0xFF9AA0A6), fontSize = (HW.S.key * HW.G.fontScale).sp, fontWeight = if (trip) FontWeight.Bold else FontWeight.Normal)
                    }
                }) { trip = !trip; Native.setFx(Fx.DLY_MODE, if (trip) 1f else 0f) }
                Label(HW.T.mode, z.label)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ScaleKnob(HW.T.dpan, Native.getFx(Fx.DLY_PAN), 0.5f, d.knob, z, "L", "R") { Native.setFx(Fx.DLY_PAN, it) }
            ScaleKnob(HW.T.fback, Native.getFx(Fx.DLY_FB), 0.35f, d.knob, z, "0", "10") { Native.setFx(Fx.DLY_FB, it) }
        }
    }
}

@Composable
fun FxDist(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.dist, HW.C.fxTitle, Fx.DIST_ON, lvl = st.fxLvl[1]) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            ScaleKnob(HW.T.amount, Native.getFx(Fx.DIST_DRIVE), 0.55f, d.knob, z, "0", "10") { Native.setFx(Fx.DIST_DRIVE, it) }
            ScaleKnob(HW.T.shape, Native.getFx(Fx.DIST_SHAPE), 0.3f, d.knob, z, "0", "10") { Native.setFx(Fx.DIST_SHAPE, it) }
        }
    }
}

@Composable
fun FxComp(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.comp, HW.C.fxTitle, Fx.COMP_ON, st.rev, st.fxLvl[2]) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ScaleKnob(HW.T.ratio, Native.getFx(Fx.COMP_RATIO), 0.35f, d.knob, z, "0", "10") { Native.setFx(Fx.COMP_RATIO, it) }
            ScaleKnob(HW.T.thres, Native.getFx(Fx.COMP_THR), 0.55f, d.knob, z, "0", "10") { Native.setFx(Fx.COMP_THR, it) }
        }
        GrDots(st.gr, z)
    }
}

/** Effektturm einspaltig (Hochformat). */
@Composable
fun FxTower(st: Studio, portrait: Boolean) {
    val d = fxDim(false)
    Column(Modifier.fillMaxWidth().background(HW.C.steelFrame).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FxMaster(st, d)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { FxPcf(st, d) }; Box(Modifier.weight(1f)) { FxDelay(st, d) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { FxDist(st, d) }; Box(Modifier.weight(1f)) { FxComp(st, d) }
        }
    }
}

/** Effekte dreispaltig (Querformat FOKUS und Zoom-Panel): [MASTER, DELAY] [PCF] [DIST, COMP]. */
@Composable
fun FxColumns(st: Studio, d: Dim, modifier: Modifier) {
    Row(modifier.background(HW.C.steelFrame), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxMaster(st, d); FxDelay(st, d)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxPcf(st, d)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxDist(st, d); FxComp(st, d)
        }
    }
}
