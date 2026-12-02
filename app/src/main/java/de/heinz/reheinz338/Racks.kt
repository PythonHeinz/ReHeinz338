package de.heinz.reheinz338

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
    var wall by mutableStateOf(false)          // Querformat: WAND statt FOKUS
    var zoom by mutableStateOf<Zoom?>(null)    // offenes Zoom-Panel der Wand
    var focus by mutableIntStateOf(0)          // 0..3 Racks, 4 FX
    var showSet by mutableStateOf(false)       // SET-Dialog (Projekt)
    var songOpen by mutableStateOf(false)      // Song/Loop-Zeile der Transportleiste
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
        TitleBar(HW.T.pattern, HW.C.patternTitle, led = st.playing, inset = 14.dp)
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HRow(4.dp) {
                SevenSeg("${"ABCD"[bank]}${sel % 8 + 1}", d.seg)
                Label(HW.T.rackNames[rack], z.label, HW.S.labelBig)
            }
            Silk(z)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (b in 0 until 4) Btn("ABCD"[b].toString(), bank == b, z, Modifier.weight(1f), h = d.keyH, glow = HW.C.backlightBankCore to HW.C.backlightBankEdge, glowText = HW.C.selection) { Native.selectPattern(rack, b * 8 + sel % 8); st.bump() }
            }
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
    val solo = Native.getSolo(ch)
    val pcf = Native.getPcfSend(ch)
    val dist = Native.getDistSend(ch)
    val comp = Native.getCompSend(ch)
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(HW.T.mix, HW.C.mixTitle)
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Fader(HW.T.mix, Native.getGain(ch), 0.8f, z, Modifier.height(d.fader)) { Native.setGain(ch, it) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Knob(HW.T.pan, Native.getPan(ch), 0.5f, d.knob, z) { Native.setPan(ch, it) }
                    Knob(HW.T.delaySend, Native.getDelaySend(ch), 0f, d.knob, z) { Native.setDelaySend(ch, it) }
                }
            }
            Silk(z)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.mute, mute, z, Modifier.weight(1f), HW.C.ledRed, d.keyH) { Native.setMute(ch, !mute); st.bump() }
                Btn(HW.T.solo, solo, z, Modifier.weight(1f), HW.C.ledGreen, d.keyH) { Native.setSolo(ch, !solo); st.bump() }
            }
            val sends = listOf(
                Triple(HW.T.dist, dist, { Native.setDistSend(ch, !dist) }),
                Triple(HW.T.pcf, pcf, { Native.setPcfSend(ch, !pcf) }),
                Triple(HW.T.comp, comp, { Native.setCompSend(ch, !comp) }))
            if (portrait) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((t, on, f) in sends) Btn(t, on, z, Modifier.weight(1f), HW.C.ledAmber, d.keyH) { f(); st.bump() }
                }
            } else {
                for ((t, on, f) in sends) Btn(t, on, z, Modifier.fillMaxWidth(), HW.C.ledAmber, d.keyH) { f(); st.bump() }
            }
        }
    }
}

/** Rack als durchgehende Frontplatte: PATTERN | Inhalt | MIX (Querformat) bzw. PATTERN und MIX oben, Inhalt darunter (Hochformat).
 *  Trennung nur ueber feine Linien, vier Schrauben in den Ecken. */
@Composable
private fun RackFrame(st: Studio, rack: Int, portrait: Boolean, zone: Zone, name: String, nameColor: Color, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m.zoneBg(zone), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            TitleBar(name, nameColor)
            Column(Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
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
private fun StepGrid(rows: Int, padH: Dp?, modifier: Modifier = Modifier, cell: @Composable RowScope.(Int) -> Unit) {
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
    var sel by remember { mutableIntStateOf(0) }
    var base by remember { mutableIntStateOf(36) }
    val cur = BassStep.unpack(Native.getBassStep(b, sel))
    fun put(n: BassStep) { Native.setBassStep(b, sel, n.pack()); st.bump() }
    val cursor = st.rackStep[b]
    RackFrame(st, b, portrait, z, HW.T.rackNames[b], HW.C.steelFrame) {
        StepGrid(if (portrait) 2 else 1, d.pad) { s ->
            val x = BassStep.unpack(Native.getBassStep(b, s))
            Pad(x.gate, cursor == s, sel == s, if (x.gate) noteName(x.note) else "", HW.C.bassPadOff, HW.C.bassPadOn, Modifier.weight(1f).fillMaxHeight()) {
                if (sel == s) put(x.copy(gate = !x.gate)) else sel = s
            }
        }
        Silk(z)
        HRow(3.dp) {
            Label(HW.T.editStep, z.label)
            SevenSeg("%02d".format(sel + 1), d.seg)
            Btn(HW.T.back, false, z, Modifier.weight(1f), h = d.keyH) { sel = (sel + 15) % 16 }
            Btn(HW.T.step, false, z, Modifier.weight(1f), h = d.keyH) { sel = (sel + 1) % 16 }
            Btn(HW.T.rest, !cur.gate, z, Modifier.weight(1f), h = d.keyH) { put(cur.copy(gate = false)); sel = (sel + 1) % 16 }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Btn(HW.T.accent, cur.accent, z, Modifier.weight(1f), HW.C.ledRed, d.keyH) { put(cur.copy(accent = !cur.accent)) }
            Btn(HW.T.slide, cur.slide, z, Modifier.weight(1f), HW.C.ledGreen, d.keyH) { put(cur.copy(slide = !cur.slide)) }
            Btn(HW.T.down, false, z, Modifier.weight(1f), h = d.keyH) { base = (base - 12).coerceAtLeast(24) }
            Btn(HW.T.up, false, z, Modifier.weight(1f), h = d.keyH) { base = (base + 12).coerceAtMost(60) }
            Btn(HW.T.clear, false, z, Modifier.weight(1f), h = d.keyH) { put(BassStep(false, false, false, cur.note)) }
        }
        Silk(z)
        Piano(base, d.whites, if (cur.gate) cur.note else -1, Modifier.fillMaxWidth().weight(1f).heightIn(min = 48.dp)) { n ->
            put(cur.copy(gate = true, note = n.coerceIn(12, 96)))
            Native.previewBass(b, n)
            sel = (sel + 1) % 16
        }
        Silk(z)
        BassKnobs(b, d.knob, z)
    }
}

/** Waveform-Schalter und sechs Regler eines 303-Racks (IDs der Engine: 0 CUTOFF, 1 RESO, 2 ENV MOD, 3 DECAY, 4 ACCENT, 5 WAVE, 6 TUNE). */
@Composable
fun BassKnobs(b: Int, knob: Dp, z: Zone) {
    val ids = intArrayOf(6, 0, 1, 2, 3, 4)
    val defs = floatArrayOf(0.5f, 0.35f, 0.6f, 0.6f, 0.4f, 0.7f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        var sq by remember { mutableStateOf(Native.getBassParam(b, 5) > 0.5f) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SlideSwitch(sq, z, leftIcon = { WaveIcon(false, z.label) }, rightIcon = { WaveIcon(true, z.label) }) { sq = !sq; Native.setBassParam(b, 5, if (sq) 1f else 0f) }
            Label(HW.T.waveform, z.label)
        }
        for (i in 0 until 6) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Knob(HW.T.bassKnobs[i], Native.getBassParam(b, ids[i]), defs[i], knob, z) { Native.setBassParam(b, ids[i], it) }
        }
    }
}

/** Spalten des Potifelds: Kuerzel und Stimme (-1 = AC, Akzent-Pegel). DRUM 1: AC + 11 Stimmen; DRUM 2: AC + 10 Stimmen (CC = Becken). */
private fun drumCols(machine: Int): List<Pair<String, Int>> =
    if (machine == 0) HW.T.drum1Cols.mapIndexed { i, n -> n to i - 1 }
    else HW.T.drum2Cols.zip(listOf(-1, 0, 1, 2, 3, 4, 5, 6, 10, 9, 8))

/**
 * Potifeld der Drums: Kopfzeile (Spaltenname, antippen = Spur waehlen und anhoeren), LEVEL, TUNE, DECAY.
 * AC regelt die Lautstaerke akzentuierter Schritte. scroll = feste Spaltenbreite, seitlich verschiebbar (Hochformat).
 */
@Composable
fun DrumKnobField(machine: Int, sel: Int, onSel: (Int) -> Unit, z: Zone, scroll: Boolean, modifier: Modifier = Modifier) {
    val cols = drumCols(machine)
    val kd = (if (machine == 0) HW.G.drum1MiniKnobDp else HW.G.drum2MiniKnobDp).dp
    val rowH = kd + 6.dp
    val lvl = if (machine == 0) KnobStyle.RED else z.knob
    val tun = if (machine == 0) KnobStyle.WHITE else z.knob
    val mod = if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier
    Row(mod, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        Column(Modifier.width(34.dp), horizontalAlignment = Alignment.End) {
            Spacer(Modifier.height(20.dp))
            for (t in listOf(HW.T.level, HW.T.tune, HW.T.decay)) Box(Modifier.height(rowH), contentAlignment = Alignment.CenterEnd) { Label(t, z.label, 7f) }
        }
        for ((i, col) in cols.withIndex()) {
            val v = col.second
            val cm = if (scroll) Modifier.width(38.dp) else Modifier.weight(1f)
            Column(cm, horizontalAlignment = Alignment.CenterHorizontally) {
                val shape = RoundedCornerShape(2.dp)
                val hm = Modifier.padding(horizontal = 2.dp, vertical = 1.dp).fillMaxWidth().height(18.dp)
                    .background(if (machine == 0) HW.C.drum1LabelBadgeBg else HW.C.drum2Head, shape)
                    .border(if (sel == i) 1.5.dp else 0.dp, if (sel == i) HW.C.ledAmber else Color.Transparent, shape)
                    .clickable { onSel(i); if (v >= 0) Native.previewDrum(machine, v) }
                Box(hm, contentAlignment = Alignment.Center) {
                    Text(col.first, color = if (machine == 0) HW.C.drum1LabelBadgeText else HW.C.titleText, fontSize = (7.5f * HW.G.fontScale).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                key(i) {
                    if (v < 0) Knob("", Native.getAccentLevel(), 1f, kd, z, lvl) { Native.setAccentLevel(it) }
                    else Knob("", Native.getDrumParam(machine, v, 0), 0.8f, kd, z, lvl) { Native.setDrumParam(machine, v, 0, it) }
                    if (v < 0) { Spacer(Modifier.height(rowH)); Spacer(Modifier.height(rowH)) }
                    else {
                        Knob("", Native.getDrumParam(machine, v, 1), 0.5f, kd, z, tun) { Native.setDrumParam(machine, v, 1, it) }
                        Knob("", Native.getDrumParam(machine, v, 2), 0.5f, kd, z, tun) { Native.setDrumParam(machine, v, 2, it) }
                    }
                }
            }
        }
    }
}

@Composable
fun DrumRack(st: Studio, machine: Int, portrait: Boolean) {
    st.track()
    val rack = 2 + machine
    val z = if (machine == 0) HW.Drum1 else HW.Drum2
    var sel by remember { mutableIntStateOf(1) }
    val cols = drumCols(machine)
    val voice = cols[sel.coerceIn(0, cols.size - 1)].second
    val cursor = st.rackStep[rack]
    RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], if (machine == 0) HW.C.steelFrame else HW.C.drum2Head) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { DrumKnobField(machine, sel, { sel = it }, z, portrait, Modifier.fillMaxWidth()) }
            if (machine == 0) RotarySelector(HW.T.drum1Cols, sel, z) { sel = it; val v = it - 1; if (v >= 0) Native.previewDrum(0, v) }
        }
        Label(if (voice < 0) HW.T.acc else HW.T.drumLongNames[voice], z.label, HW.S.labelBig)
        if (machine == 1) Spacer(Modifier.weight(1f))
        StepGrid(1, if (machine == 1) (if (portrait) 40.dp else 36.dp) else null, if (machine == 0) Modifier.weight(1f) else Modifier) { s ->
            val on = if (voice < 0) Native.getDrumAccent(machine, s) else Native.getDrumStep(machine, voice, s)
            val toggle = {
                if (voice < 0) Native.setDrumAccent(machine, s, !on) else Native.setDrumStep(machine, voice, s, !on)
                st.bump()
            }
            if (machine == 0) {
                val g = HW.C.d1Group[s / 4]
                Pad(on, cursor == s, false, "", HW.C.d1PadOff, lerp(g, Color.White, 0.25f), Modifier.weight(1f).fillMaxHeight(), HW.C.padLed) { toggle() }
            } else {
                Pad(on, cursor == s, false, "", HW.C.d2Pad, HW.C.d2PadOn, Modifier.weight(1f).fillMaxHeight(), HW.C.d2PadLed, ledBar = true) { toggle() }
            }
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
private fun FxPanel(title: String, color: Color, powerId: Int?, content: @Composable ColumnScope.() -> Unit) {
    val z = HW.Fx
    var on by remember { mutableStateOf(powerId == null || Native.getFx(powerId) > 0.5f) }
    Column(Modifier.fillMaxWidth().zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(title, color, led = if (powerId == null) null else on)
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (powerId != null) Btn(HW.T.on, on, z, Modifier.width(44.dp), HW.C.ledGreen, 20.dp) { on = !on; Native.setFx(powerId, if (on) 1f else 0f) }
            content()
        }
    }
}

@Composable
fun FxMaster(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.master, HW.C.masterTitle, null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Meter(st.meterL, st.meterR, Modifier.width(30.dp).height(d.knob + 10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Led(maxOf(st.meterL, st.meterR) > 0.98f, HW.C.ledRed)
                Label(HW.T.clip, z.label)
            }
            Knob(HW.T.vol, Native.getFx(Fx.MASTER), 0.85f, d.knob, z) { Native.setFx(Fx.MASTER, it) }
        }
    }
}

@Composable
fun FxPcf(d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.pcf, HW.C.fxTitle, Fx.PCF_ON) {
        var pat by remember { mutableIntStateOf(Native.getPcfPattern()) }
        var lp by remember { mutableStateOf(Native.getFx(Fx.PCF_MODE) < 0.5f) }
        HRow(3.dp) {
            Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 23) % 24; Native.setPcfPattern(pat) }
            SevenSeg("%02d".format(pat + 1), d.seg)
            Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 1) % 24; Native.setPcfPattern(pat) }
            Rocker(HW.T.lp, HW.T.bp, !lp, z, Modifier.weight(1f), d.keyH) { lp = !lp; Native.setFx(Fx.PCF_MODE, if (lp) 0f else 1f) }
        }
        val ids = intArrayOf(Fx.PCF_FREQ, Fx.PCF_RESO, Fx.PCF_DEPTH, Fx.PCF_MIX)
        val defs = floatArrayOf(0.5f, 0.4f, 0.5f, 0.6f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0 until 4) Fader(HW.T.pcfFaders[i], Native.getFx(ids[i]), defs[i], z, Modifier.height(d.fader * 0.9f)) { Native.setFx(ids[i], it) }
        }
        key(pat) {
            Row(Modifier.fillMaxWidth().height(d.bars).well().padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (s in 0 until 16) BarSlider(Native.getPcfStep(s), Modifier.weight(1f).fillMaxHeight()) { Native.setPcfStep(s, it) }
            }
        }
    }
}

@Composable
fun FxDelay(d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.delay, HW.C.fxTitle, Fx.DLY_ON) {
        var n by remember { mutableIntStateOf(Native.delaySteps()) }
        var trip by remember { mutableStateOf(Native.getFx(Fx.DLY_MODE) > 0.5f) }
        fun setSteps(v: Int) { n = v.coerceIn(1, 16); Native.setFx(Fx.DLY_TIME, (n - 1) / 15f) }
        HRow(3.dp) {
            Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n - 1) }
            SevenSeg("%02d".format(n), d.seg)
            Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n + 1) }
            Label(HW.T.steps, z.label)
            Rocker(HW.T.eighth, HW.T.triplet, trip, z, Modifier.weight(1f), d.keyH) { trip = !trip; Native.setFx(Fx.DLY_MODE, if (trip) 1f else 0f) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Knob(HW.T.dpan, Native.getFx(Fx.DLY_PAN), 0.5f, d.knob, z) { Native.setFx(Fx.DLY_PAN, it) }
            Knob(HW.T.fback, Native.getFx(Fx.DLY_FB), 0.35f, d.knob, z) { Native.setFx(Fx.DLY_FB, it) }
            Knob(HW.T.mix, Native.getFx(Fx.DLY_MIX), 0.25f, d.knob, z) { Native.setFx(Fx.DLY_MIX, it) }
        }
    }
}

@Composable
fun FxDist(d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.dist, HW.C.fxTitle, Fx.DIST_ON) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Knob(HW.T.amount, Native.getFx(Fx.DIST_DRIVE), 0.55f, d.knob, z) { Native.setFx(Fx.DIST_DRIVE, it) }
            Knob(HW.T.shape, Native.getFx(Fx.DIST_SHAPE), 0.3f, d.knob, z) { Native.setFx(Fx.DIST_SHAPE, it) }
            Knob(HW.T.mix, Native.getFx(Fx.DIST_MIX), 0.7f, d.knob, z) { Native.setFx(Fx.DIST_MIX, it) }
        }
    }
}

@Composable
fun FxComp(st: Studio, d: Dim) {
    val z = HW.Fx
    FxPanel(HW.T.comp, HW.C.fxTitle, Fx.COMP_ON) {
        Label(HW.T.grLabel, z.label)
        GrChain(st.gr, Modifier.fillMaxWidth().height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Knob(HW.T.ratio, Native.getFx(Fx.COMP_RATIO), 0.35f, d.knob, z) { Native.setFx(Fx.COMP_RATIO, it) }
            Knob(HW.T.thres, Native.getFx(Fx.COMP_THR), 0.55f, d.knob, z) { Native.setFx(Fx.COMP_THR, it) }
            Knob(HW.T.makeup, Native.getFx(Fx.COMP_MAKEUP), 0.3f, d.knob, z) { Native.setFx(Fx.COMP_MAKEUP, it) }
        }
    }
}

/** Effektturm einspaltig (Hochformat). */
@Composable
fun FxTower(st: Studio, portrait: Boolean) {
    val d = fxDim(portrait)
    Column(Modifier.fillMaxWidth().background(HW.C.steelFrame).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FxMaster(st, d); FxPcf(d); FxDelay(d); FxDist(d); FxComp(st, d)
    }
}

/** Effekte dreispaltig (Querformat FOKUS und Zoom-Panel): [MASTER, DELAY] [PCF] [DIST, COMP]. */
@Composable
fun FxColumns(st: Studio, d: Dim, modifier: Modifier) {
    Row(modifier.background(HW.C.steelFrame), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxMaster(st, d); FxDelay(d)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxPcf(d)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FxDist(d); FxComp(st, d)
        }
    }
}
