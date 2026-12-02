package de.heinz.reheinz338

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Gemeinsamer Zustand der Oberflaeche. Aenderungen am Muster zaehlen 'rev' hoch, damit sich Anzeigen neu lesen. */
class Studio {
    var rev by mutableIntStateOf(0)
    var step by mutableIntStateOf(-1)
    var playing by mutableStateOf(false)
    var bpm by mutableFloatStateOf(124f)
    var shuffle by mutableFloatStateOf(0f)
    var meterL by mutableFloatStateOf(0f)
    var meterR by mutableFloatStateOf(0f)
    fun bump() { rev++ }
    /** Liest 'rev', damit der aufrufende Composable bei Aenderungen neu gezeichnet wird. */
    fun track(): Int = rev
}

private val RACK_NAMES = listOf("303 A", "303 B", "808", "909")

/** Pattern-Block: Bank A-D, Pattern 1-8, Loeschen, Kopieren. Wechsel wirkt am Taktanfang. */
@Composable
fun PatternBlock(st: Studio, rack: Int, modifier: Modifier) {
    st.track()
    var copyMode by remember { mutableStateOf(false) }
    val sel = Native.selectedPattern(rack)
    val playing = Native.playingPattern(rack)
    val bank = sel / 8
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        HRow(3.dp) {
            SevenSeg("${"ABCD"[bank]}${sel % 8 + 1}", 24.dp)
            Label(RACK_NAMES[rack], Pal.Amber, 10)
        }
        HRow(2.dp) {
            for (b in 0 until 4) Btn("ABCD"[b].toString(), bank == b, Modifier.weight(1f)) { Native.selectPattern(rack, b * 8 + sel % 8); st.bump() }
        }
        for (rowIdx in 0 until 2) {
            HRow(2.dp) {
                for (k in 0 until 4) {
                    val n = rowIdx * 4 + k
                    val idx = bank * 8 + n
                    Btn("${n + 1}", sel == idx, Modifier.weight(1f), if (playing == idx && sel != idx) Pal.Green else Pal.Amber) {
                        if (copyMode) { Native.copyPattern(rack, idx); copyMode = false }
                        else Native.selectPattern(rack, idx)
                        st.bump()
                    }
                }
            }
        }
        HRow(2.dp) {
            Btn("CLR", false, Modifier.weight(1f)) { Native.clearPattern(rack); st.bump() }
            Btn("COPY", copyMode, Modifier.weight(1f), Pal.Red) { copyMode = !copyMode }
        }
    }
}

/** MIX-Kanal rechts: Lautstaerke, Pan, Delay-Send, Mute, Solo, Routing zu DIST / PCF / COMP. */
@Composable
fun MixChannel(st: Studio, ch: Int, knob: Dp, modifier: Modifier) {
    st.track()
    var mute by remember { mutableStateOf(Native.getMute(ch)) }
    var solo by remember { mutableStateOf(Native.getSolo(ch)) }
    var send by remember { mutableStateOf(Native.getPcfSend(ch)) }
    var dist by remember { mutableStateOf(Native.getDistSend(ch)) }
    var comp by remember { mutableStateOf(Native.getCompSend(ch)) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HRow(2.dp) {
            Knob("MIX", Native.getGain(ch), 0.8f, knob) { Native.setGain(ch, it) }
            Knob("PAN", Native.getPan(ch), 0.5f, knob) { Native.setPan(ch, it) }
            Knob("DELAY", Native.getDelaySend(ch), 0f, knob) { Native.setDelaySend(ch, it) }
        }
        HRow(2.dp) {
            Btn("M", mute, Modifier, Pal.Red) { mute = !mute; Native.setMute(ch, mute) }
            Btn("S", solo, Modifier, Pal.Green) { solo = !solo; Native.setSolo(ch, solo) }
            Btn("DIST", dist) { dist = !dist; Native.setDistSend(ch, dist) }
            Btn("PCF", send) { send = !send; Native.setPcfSend(ch, send) }
            Btn("COMP", comp) { comp = !comp; Native.setCompSend(ch, comp) }
        }
    }
}

/** Rahmen eines Racks: Pattern links, Inhalt Mitte, Mix rechts (Querformat) bzw. untereinander (Hochformat). */
@Composable
fun RackFrame(st: Studio, rack: Int, compact: Boolean, content: @Composable () -> Unit) {
    if (compact) {
        Row(Modifier.fillMaxWidth().metalPanel().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PatternBlock(st, rack, Modifier.width(128.dp))
            Box(Modifier.weight(1f)) { content() }
            MixChannel(st, rack, 28.dp, Modifier.width(150.dp))
        }
    } else {
        Column(Modifier.fillMaxWidth().metalPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PatternBlock(st, rack, Modifier.weight(1f))
                MixChannel(st, rack, 40.dp, Modifier.width(170.dp))
            }
            content()
        }
    }
}

/** 16 Schritt-Taster, ein- oder zweizeilig. */
@Composable
fun StepGrid(rows: Int, padH: Dp, cell: @Composable RowScope.(Int) -> Unit) {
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
fun BassRack(st: Studio, b: Int, compact: Boolean) {
    st.track()
    var sel by remember { mutableIntStateOf(0) }
    var base by remember { mutableIntStateOf(36) }
    val cur = BassStep.unpack(Native.getBassStep(b, sel))
    fun put(n: BassStep) { Native.setBassStep(b, sel, n.pack()); st.bump() }
    val knob = if (compact) 30.dp else 48.dp
    RackFrame(st, b, compact) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StepGrid(if (compact) 1 else 2, if (compact) 30.dp else 44.dp) { s ->
                val x = BassStep.unpack(Native.getBassStep(b, s))
                StepPad(x.gate, st.step == s, sel == s, if (x.gate) noteName(x.note) else "", Modifier.weight(1f).fillMaxHeight()) {
                    if (sel == s) put(x.copy(gate = !x.gate)) else sel = s
                }
            }
            HRow(3.dp) {
                // Bearbeiten wie beim Original: Schritt waehlen, Taste = Tonhoehe, danach springt der Cursor weiter
                Label("EDIT", Pal.TxtDim, 9)
                SevenSeg("%02d".format(sel + 1), 22.dp)
                Btn("BACK", false) { sel = (sel + 15) % 16 }
                Btn("STEP", false) { sel = (sel + 1) % 16 }
                Btn("DOWN", false) { base = (base - 12).coerceAtLeast(24) }
                Btn("UP", false) { base = (base + 12).coerceAtMost(60) }
                Btn("ACC", cur.accent, Modifier, Pal.Red) { put(cur.copy(accent = !cur.accent)) }
                Btn("SLD", cur.slide, Modifier, Pal.Green) { put(cur.copy(slide = !cur.slide)) }
                Btn("REST", !cur.gate) { put(cur.copy(gate = false)); sel = (sel + 1) % 16 }
                Label(noteName(base), Pal.Txt, 10)
            }
            Piano(base, if (compact) 15 else 15, if (cur.gate) cur.note else -1, Modifier.fillMaxWidth().height(if (compact) 44.dp else 64.dp)) { n ->
                put(cur.copy(gate = true, note = n.coerceIn(12, 96)))
                Native.previewBass(b, n)
                sel = (sel + 1) % 16
            }
            val names = listOf("CUTOFF", "RESO", "ENVMOD", "DECAY", "ACCENT", "WAVE", "TUNE")
            val defs = listOf(0.35f, 0.6f, 0.6f, 0.4f, 0.7f, 0f, 0.5f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (id in 0 until 7) {
                    if (id == 5) {
                        var sq by remember { mutableStateOf(Native.getBassParam(b, 5) > 0.5f) }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Btn(if (sq) "SQR" else "SAW", sq, Modifier.height(knob)) { sq = !sq; Native.setBassParam(b, 5, if (sq) 1f else 0f) }
                            Label("WAVE")
                        }
                    } else Knob(names[id], Native.getBassParam(b, id), defs[id], knob) { Native.setBassParam(b, id, it) }
                }
            }
        }
    }
}

@Composable
fun DrumRack(st: Studio, machine: Int, compact: Boolean) {
    st.track()
    val rack = 2 + machine
    var voice by remember { mutableIntStateOf(0) }
    val knob = if (compact) 30.dp else 48.dp
    RackFrame(st, rack, compact) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Instrument waehlen (antippen hoert an)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (v in 0 until 11) {
                    val has = (0 until 16).any { Native.getDrumStep(machine, v, it) }
                    Btn(DRUM_NAMES[v], voice == v, Modifier.weight(1f), if (has) Pal.Amber else Pal.Green) {
                        voice = v
                        Native.previewDrum(machine, v)
                    }
                }
            }
            StepGrid(if (compact) 1 else 2, if (compact) 28.dp else 44.dp) { s ->
                StepPad(Native.getDrumStep(machine, voice, s), st.step == s, false, "", Modifier.weight(1f)) {
                    Native.setDrumStep(machine, voice, s, !Native.getDrumStep(machine, voice, s))
                    st.bump()
                }
            }
            HRow(2.dp) {
                Label("ACCENT", Pal.TxtDim, 9)
            }
            StepGrid(1, if (compact) 14.dp else 22.dp) { s ->
                StepPad(Native.getDrumAccent(machine, s), st.step == s, false, "", Modifier.weight(1f)) {
                    Native.setDrumAccent(machine, s, !Native.getDrumAccent(machine, s))
                    st.bump()
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Label(DRUM_NAMES[voice], Pal.Txt, 11)
                Knob("LEVEL", Native.getDrumParam(machine, voice, 0), 0.8f, knob) { Native.setDrumParam(machine, voice, 0, it) }
                Knob("TUNE", Native.getDrumParam(machine, voice, 1), 0.5f, knob) { Native.setDrumParam(machine, voice, 1, it) }
                Knob("DECAY", Native.getDrumParam(machine, voice, 2), 0.5f, knob) { Native.setDrumParam(machine, voice, 2, it) }
            }
        }
    }
}

@Composable
private fun FxOn(label: String, id: Int) {
    var on by remember { mutableStateOf(Native.getFx(id) > 0.5f) }
    Btn(label, on) { on = !on; Native.setFx(id, if (on) 1f else 0f) }
}

/** Effektturm: Master mit Pegelanzeige, PCF, Delay, Distortion, Kompressor. */
@Composable
fun FxTower(st: Studio, compact: Boolean) {
    val knob = if (compact) 30.dp else 44.dp
    Column(Modifier.fillMaxWidth().metalPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section("MASTER") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meter(st.meterL, st.meterR, Modifier.width(26.dp).height(knob + 8.dp))
                Knob("VOL", Native.getFx(Fx.MASTER), 0.85f, knob) { Native.setFx(Fx.MASTER, it) }
            }
        }
        Section("PCF") {
            FxOn("PCF", Fx.PCF_ON)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Knob("FREQ", Native.getFx(Fx.PCF_FREQ), 0.5f, knob) { Native.setFx(Fx.PCF_FREQ, it) }
                Knob("RESO", Native.getFx(Fx.PCF_RESO), 0.4f, knob) { Native.setFx(Fx.PCF_RESO, it) }
                Knob("DEPTH", Native.getFx(Fx.PCF_DEPTH), 0.5f, knob) { Native.setFx(Fx.PCF_DEPTH, it) }
                Knob("MIX", Native.getFx(Fx.PCF_MIX), 0.6f, knob) { Native.setFx(Fx.PCF_MIX, it) }
            }
            Row(Modifier.fillMaxWidth().height(if (compact) 40.dp else 60.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (s in 0 until 16) {
                    BarSlider(Native.getPcfStep(s), Modifier.weight(1f).height(if (compact) 40.dp else 60.dp)) { Native.setPcfStep(s, it) }
                }
            }
        }
        Section("DELAY") {
            FxOn("DELAY", Fx.DLY_ON)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Knob("TIME", Native.getFx(Fx.DLY_TIME), 0.5f, knob) { Native.setFx(Fx.DLY_TIME, it) }
                Knob("FEEDBK", Native.getFx(Fx.DLY_FB), 0.35f, knob) { Native.setFx(Fx.DLY_FB, it) }
                Knob("MIX", Native.getFx(Fx.DLY_MIX), 0.25f, knob) { Native.setFx(Fx.DLY_MIX, it) }
            }
        }
        Section("DIST") {
            FxOn("DIST", Fx.DIST_ON)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Knob("DRIVE", Native.getFx(Fx.DIST_DRIVE), 0.55f, knob) { Native.setFx(Fx.DIST_DRIVE, it) }
                Knob("SHAPE", Native.getFx(Fx.DIST_SHAPE), 0.3f, knob) { Native.setFx(Fx.DIST_SHAPE, it) }
                Knob("MIX", Native.getFx(Fx.DIST_MIX), 0.7f, knob) { Native.setFx(Fx.DIST_MIX, it) }
            }
        }
        Section("COMP") {
            FxOn("COMP", Fx.COMP_ON)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Knob("THRESH", Native.getFx(Fx.COMP_THR), 0.55f, knob) { Native.setFx(Fx.COMP_THR, it) }
                Knob("RATIO", Native.getFx(Fx.COMP_RATIO), 0.35f, knob) { Native.setFx(Fx.COMP_RATIO, it) }
                Knob("MAKEUP", Native.getFx(Fx.COMP_MAKEUP), 0.3f, knob) { Native.setFx(Fx.COMP_MAKEUP, it) }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Label(title, Pal.Amber, 10)
        content()
    }
}
