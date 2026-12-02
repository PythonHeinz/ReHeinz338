package de.heinz.reheinz338

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    fun bump() { rev++ }
    /** Liest 'rev', damit der aufrufende Composable bei Aenderungen neu gezeichnet wird. */
    fun track(): Int = rev
}

/** Masse je Ausrichtung. */
private class Dim(portrait: Boolean) {
    val knob = if (portrait) HW.S.knobPortrait else HW.S.knobLandscape
    val keyH = if (portrait) HW.S.keyHeightPortrait else HW.S.keyHeight
    val pad = if (portrait) HW.S.padPortrait else HW.S.padLandscape
    val seg = if (portrait) HW.S.ledSegBig else HW.S.ledSeg
    val piano = if (portrait) HW.S.pianoPortrait else HW.S.pianoLandscape
    val whites = if (portrait) 15 else 8
    val fader = if (portrait) 110.dp else 64.dp
}

/** PATTERN-Spalte: Bank A-D, Pattern 1-8, CLR/COPY, Schrittzahl. Wechsel wirkt am Taktanfang. */
@Composable
fun PatternColumn(st: Studio, rack: Int, portrait: Boolean, modifier: Modifier) {
    st.track()
    val d = Dim(portrait)
    val z = HW.PatternCol
    var copyMode by remember { mutableStateOf(false) }
    val sel = Native.selectedPattern(rack)
    val playing = Native.playingPattern(rack)
    val bank = sel / 8
    val len = Native.stepLen(rack)
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(HW.T.pattern, HW.C.patternTitle, led = st.playing)
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HRow(4.dp) {
                SevenSeg("${"ABCD"[bank]}${sel % 8 + 1}", d.seg)
                Label(HW.T.rackNames[rack], z.label, HW.S.labelBig)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (b in 0 until 4) Btn("ABCD"[b].toString(), bank == b, z, Modifier.weight(1f), h = d.keyH) { Native.selectPattern(rack, b * 8 + sel % 8); st.bump() }
            }
            for (rowIdx in 0 until 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (k in 0 until 4) {
                        val n = rowIdx * 4 + k
                        val idx = bank * 8 + n
                        Btn("${n + 1}", sel == idx, z, Modifier.weight(1f), if (playing == idx && sel != idx) HW.C.ledGreen else HW.C.keyActive, d.keyH) {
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
            Label(HW.T.steps, z.label)
            HRow(2.dp) {
                Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { Native.setStepLen(rack, len - 1); st.bump() }
                SevenSeg("%02d".format(len), d.seg)
                Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { Native.setStepLen(rack, len + 1); st.bump() }
            }
        }
    }
}

/** MIX-Streifen: Fader, Pan, Delay-Send, Mute, Solo, Routing zu DIST / PCF / COMP. */
@Composable
fun MixStrip(st: Studio, ch: Int, portrait: Boolean, modifier: Modifier) {
    st.track()
    val d = Dim(portrait)
    val z = HW.Mix
    var mute by remember { mutableStateOf(Native.getMute(ch)) }
    var solo by remember { mutableStateOf(Native.getSolo(ch)) }
    var pcf by remember { mutableStateOf(Native.getPcfSend(ch)) }
    var dist by remember { mutableStateOf(Native.getDistSend(ch)) }
    var comp by remember { mutableStateOf(Native.getCompSend(ch)) }
    Column(modifier.zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(HW.T.mix, HW.C.mixTitle)
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Fader(HW.T.mix, Native.getGain(ch), 0.8f, z, Modifier.height(d.fader)) { Native.setGain(ch, it) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Knob(HW.T.pan, Native.getPan(ch), 0.5f, d.knob, z) { Native.setPan(ch, it) }
                    Knob(HW.T.delaySend, Native.getDelaySend(ch), 0f, d.knob, z) { Native.setDelaySend(ch, it) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.mute, mute, z, Modifier.weight(1f), HW.C.ledRed, d.keyH) { mute = !mute; Native.setMute(ch, mute) }
                Btn(HW.T.solo, solo, z, Modifier.weight(1f), HW.C.ledGreen, d.keyH) { solo = !solo; Native.setSolo(ch, solo) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Btn(HW.T.dist, dist, z, Modifier.weight(1f), HW.C.ledAmber, d.keyH) { dist = !dist; Native.setDistSend(ch, dist) }
                Btn(HW.T.pcf, pcf, z, Modifier.weight(1f), HW.C.ledAmber, d.keyH) { pcf = !pcf; Native.setPcfSend(ch, pcf) }
                Btn(HW.T.comp, comp, z, Modifier.weight(1f), HW.C.ledAmber, d.keyH) { comp = !comp; Native.setCompSend(ch, comp) }
            }
        }
    }
}

/** Rack: Querformat PATTERN | Inhalt | MIX nebeneinander, Hochformat PATTERN und MIX oben, Inhalt darunter. */
@Composable
private fun RackFrame(st: Studio, rack: Int, portrait: Boolean, zone: Zone, name: String, nameColor: Color, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m.zoneBg(zone), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            TitleBar(name, nameColor)
            Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
        }
    }
    if (portrait) {
        Column(Modifier.fillMaxWidth().background(HW.C.steelFrame), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PatternColumn(st, rack, true, Modifier.weight(1f).fillMaxHeight())
                MixStrip(st, rack, true, Modifier.weight(1f).fillMaxHeight())
            }
            body(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(HW.C.steelFrame), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            PatternColumn(st, rack, false, Modifier.width(HW.S.patternWidth).fillMaxHeight())
            body(Modifier.weight(1f).fillMaxHeight())
            MixStrip(st, rack, false, Modifier.width(HW.S.mixWidth).fillMaxHeight())
        }
    }
}

/** 16 Schritt-Taster, ein- oder zweizeilig. */
@Composable
private fun StepGrid(rows: Int, padH: Dp, cell: @Composable RowScope.(Int) -> Unit) {
    val per = 16 / rows
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().height(padH), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (k in 0 until per) cell(r * per + k)
            }
        }
    }
}

@Composable
fun BassRack(st: Studio, b: Int, portrait: Boolean) {
    st.track()
    val d = Dim(portrait)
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
        Piano(base, d.whites, if (cur.gate) cur.note else -1, Modifier.fillMaxWidth().height(d.piano)) { n ->
            put(cur.copy(gate = true, note = n.coerceIn(12, 96)))
            Native.previewBass(b, n)
            sel = (sel + 1) % 16
        }
        // Parameter-IDs der Engine: 0 CUTOFF, 1 RESO, 2 ENV MOD, 3 DECAY, 4 ACCENT, 5 WAVE, 6 TUNE
        val ids = intArrayOf(6, 0, 1, 2, 3, 4)
        val defs = floatArrayOf(0.5f, 0.35f, 0.6f, 0.6f, 0.4f, 0.7f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            var sq by remember { mutableStateOf(Native.getBassParam(b, 5) > 0.5f) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Btn(if (sq) HW.T.square else HW.T.saw, sq, z, Modifier.width(36.dp), HW.C.ledAmber, d.keyH) { sq = !sq; Native.setBassParam(b, 5, if (sq) 1f else 0f) }
                Label(HW.T.waveform, z.label)
            }
            for (i in 0 until 6) Knob(HW.T.bassKnobs[i], Native.getBassParam(b, ids[i]), defs[i], d.knob, z) { Native.setBassParam(b, ids[i], it) }
        }
    }
}

@Composable
fun DrumRack(st: Studio, machine: Int, portrait: Boolean) {
    st.track()
    val d = Dim(portrait)
    val rack = 2 + machine
    val z = if (machine == 0) HW.Drum1 else HW.Drum2
    var voice by remember { mutableIntStateOf(0) }
    val cursor = st.rackStep[rack]
    RackFrame(st, rack, portrait, z, HW.T.rackNames[rack], if (machine == 0) HW.C.steelFrame else HW.C.drum2Head) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (v in 0 until 11) Btn(HW.T.drumNames[v], voice == v, z, Modifier.weight(1f), HW.C.keyActive, d.keyH) {
                voice = v
                Native.previewDrum(machine, v)
            }
        }
        StepGrid(if (portrait) 2 else 1, d.pad) { s ->
            val on = Native.getDrumStep(machine, voice, s)
            val toggle = {
                Native.setDrumStep(machine, voice, s, !on)
                st.bump()
            }
            if (machine == 0) {
                val g = HW.C.d1Group[s / 4]
                Pad(on, cursor == s, false, "", g.copy(alpha = 0.35f), g, Modifier.weight(1f).fillMaxHeight()) { toggle() }
            } else {
                Pad(on, cursor == s, false, "", HW.C.d2Pad, HW.C.d2Pad, Modifier.weight(1f).fillMaxHeight(), led = true) { toggle() }
            }
        }
        Label(HW.T.acc, z.label)
        StepGrid(1, if (portrait) 26.dp else 14.dp) { s ->
            Pad(Native.getDrumAccent(machine, s), cursor == s, false, "", HW.C.d1PadOff, HW.C.ledAmber, Modifier.weight(1f).fillMaxHeight()) {
                Native.setDrumAccent(machine, s, !Native.getDrumAccent(machine, s))
                st.bump()
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Label(HW.T.drumLongNames[voice], z.label, HW.S.labelBig)
            key(voice) {
                Knob(HW.T.level, Native.getDrumParam(machine, voice, 0), 0.8f, d.knob, z) { Native.setDrumParam(machine, voice, 0, it) }
                Knob(HW.T.tune, Native.getDrumParam(machine, voice, 1), 0.5f, d.knob, z) { Native.setDrumParam(machine, voice, 1, it) }
                Knob(HW.T.decay, Native.getDrumParam(machine, voice, 2), 0.5f, d.knob, z) { Native.setDrumParam(machine, voice, 2, it) }
            }
        }
    }
}

/** Ein-/Aus-Zustand eines Effekts, mit Titelbalken-LED. */
@Composable
private fun FxPanel(title: String, color: Color, powerId: Int?, content: @Composable ColumnScope.(Boolean) -> Unit) {
    val z = HW.Fx
    var on by remember { mutableStateOf(powerId == null || Native.getFx(powerId) > 0.5f) }
    Column(Modifier.fillMaxWidth().zoneBg(z), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TitleBar(title, color, led = if (powerId == null) null else on)
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (powerId != null) {
                Btn(HW.T.on, on, z, Modifier.width(44.dp), HW.C.ledGreen, 20.dp) { on = !on; Native.setFx(powerId, if (on) 1f else 0f) }
            }
            content(on)
        }
    }
}

/** Effektturm: MASTER, PCF, DELAY, DIST, COMP (mit Gain-Reduction-LED-Kette). */
@Composable
fun FxTower(st: Studio, portrait: Boolean) {
    val d = Dim(portrait)
    val z = HW.Fx
    val k = d.knob
    Column(Modifier.fillMaxWidth().background(HW.C.steelFrame), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FxPanel(HW.T.master, HW.C.masterTitle, null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Meter(st.meterL, st.meterR, Modifier.width(30.dp).height(k + 10.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Led(maxOf(st.meterL, st.meterR) > 0.98f, HW.C.ledRed)
                    Label(HW.T.clip, z.label)
                }
                Knob(HW.T.vol, Native.getFx(Fx.MASTER), 0.85f, k, z) { Native.setFx(Fx.MASTER, it) }
            }
        }
        FxPanel(HW.T.pcf, HW.C.fxTitle, Fx.PCF_ON) {
            var pat by remember { mutableIntStateOf(Native.getPcfPattern()) }
            var lp by remember { mutableStateOf(Native.getFx(Fx.PCF_MODE) < 0.5f) }
            HRow(3.dp) {
                Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 23) % 24; Native.setPcfPattern(pat) }
                SevenSeg("%02d".format(pat + 1), d.seg)
                Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { pat = (pat + 1) % 24; Native.setPcfPattern(pat) }
                Btn(if (lp) HW.T.lp else HW.T.bp, false, z, Modifier.weight(1f), h = d.keyH) { lp = !lp; Native.setFx(Fx.PCF_MODE, if (lp) 0f else 1f) }
            }
            val ids = intArrayOf(Fx.PCF_FREQ, Fx.PCF_RESO, Fx.PCF_DEPTH, Fx.PCF_MIX)
            val defs = floatArrayOf(0.5f, 0.4f, 0.5f, 0.6f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in 0 until 4) Fader(HW.T.pcfFaders[i], Native.getFx(ids[i]), defs[i], z, Modifier.height(d.fader * 0.9f)) { Native.setFx(ids[i], it) }
            }
            key(pat) {
                Row(Modifier.fillMaxWidth().height(if (portrait) 70.dp else 44.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (s in 0 until 16) BarSlider(Native.getPcfStep(s), Modifier.weight(1f).fillMaxHeight()) { Native.setPcfStep(s, it) }
                }
            }
        }
        FxPanel(HW.T.delay, HW.C.fxTitle, Fx.DLY_ON) {
            var n by remember { mutableIntStateOf(Native.delaySteps()) }
            var trip by remember { mutableStateOf(Native.getFx(Fx.DLY_MODE) > 0.5f) }
            fun setSteps(v: Int) { n = v.coerceIn(1, 16); Native.setFx(Fx.DLY_TIME, (n - 1) / 15f) }
            HRow(3.dp) {
                Btn("-", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n - 1) }
                SevenSeg("%02d".format(n), d.seg)
                Btn("+", false, z, Modifier.width(22.dp), h = d.keyH) { setSteps(n + 1) }
                Label(HW.T.steps, z.label)
                Btn("3", trip, z, Modifier.weight(1f), HW.C.ledAmber, d.keyH) { trip = !trip; Native.setFx(Fx.DLY_MODE, if (trip) 1f else 0f) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Knob(HW.T.dpan, Native.getFx(Fx.DLY_PAN), 0.5f, k, z) { Native.setFx(Fx.DLY_PAN, it) }
                Knob(HW.T.fback, Native.getFx(Fx.DLY_FB), 0.35f, k, z) { Native.setFx(Fx.DLY_FB, it) }
                Knob(HW.T.mix, Native.getFx(Fx.DLY_MIX), 0.25f, k, z) { Native.setFx(Fx.DLY_MIX, it) }
            }
        }
        FxPanel(HW.T.dist, HW.C.fxTitle, Fx.DIST_ON) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Knob(HW.T.amount, Native.getFx(Fx.DIST_DRIVE), 0.55f, k, z) { Native.setFx(Fx.DIST_DRIVE, it) }
                Knob(HW.T.shape, Native.getFx(Fx.DIST_SHAPE), 0.3f, k, z) { Native.setFx(Fx.DIST_SHAPE, it) }
                Knob(HW.T.mix, Native.getFx(Fx.DIST_MIX), 0.7f, k, z) { Native.setFx(Fx.DIST_MIX, it) }
            }
        }
        FxPanel(HW.T.comp, HW.C.fxTitle, Fx.COMP_ON) {
            Label(HW.T.grLabel, z.label)
            GrChain(st.gr, Modifier.fillMaxWidth().height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Knob(HW.T.ratio, Native.getFx(Fx.COMP_RATIO), 0.35f, k, z) { Native.setFx(Fx.COMP_RATIO, it) }
                Knob(HW.T.thres, Native.getFx(Fx.COMP_THR), 0.55f, k, z) { Native.setFx(Fx.COMP_THR, it) }
                Knob(HW.T.makeup, Native.getFx(Fx.COMP_MAKEUP), 0.3f, k, z) { Native.setFx(Fx.COMP_MAKEUP, it) }
            }
        }
    }
}
