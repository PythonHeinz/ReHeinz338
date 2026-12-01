package de.heinz.reheinz338

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF15110E)
private val Panel = Color(0xFF241D18)
private val Amber = Color(0xFFFFB020)
private val Red = Color(0xFFFF4B3A)
private val Dim = Color(0xFF3A3029)
private val Txt = Color(0xFFE8DCCB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Native.start()
        setContent { TestUi() }
    }

    override fun onStart() {
        super.onStart()
        Native.start()
    }

    override fun onStop() {
        // Im Hintergrund kein Ton und kein Stream
        Native.setPlaying(false)
        Native.stop()
        super.onStop()
    }
}

@Composable
private fun TestUi() {
    var playing by remember { mutableStateOf(false) }
    var bpm by remember { mutableFloatStateOf(124f) }
    var shuffle by remember { mutableFloatStateOf(0f) }
    var step by remember { mutableIntStateOf(-1) }
    val bass = remember { List(2) { b -> mutableStateListOf<Int>().apply { addAll(List(16) { Native.getBassStep(b, it) }) } } }
    val drums = remember { List(2) { m -> List(11) { v -> mutableStateListOf<Boolean>().apply { addAll(List(16) { Native.getDrumStep(m, v, it) }) } } } }
    val accent = remember { List(2) { m -> mutableStateListOf<Boolean>().apply { addAll(List(16) { Native.getDrumAccent(m, it) }) } } }

    LaunchedEffect(Unit) {
        while (true) {
            step = Native.currentStep()
            delay(30)
        }
    }

    Column(
        Modifier.fillMaxWidth().background(Bg).verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("ReHeinz338 - Etappe 2 (Testoberflaeche)", color = Amber, fontSize = 16.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                playing = !playing
                Native.setPlaying(playing)
            }) { Text(if (playing) "STOP" else "PLAY") }
            Text("%03d".format(bpm.toInt()), color = Red, fontSize = 28.sp)
            Text("BPM", color = Txt, fontSize = 12.sp)
        }
        LabeledSlider("Tempo", bpm, 60f, 180f) { bpm = it; Native.setBpm(it) }
        LabeledSlider("Shuffle", shuffle, 0f, 1f) { shuffle = it; Native.setShuffle(it) }

        for (b in 0..1) BassPanel(b, if (b == 0) "303 A" else "303 B", bass[b], step)
        DrumPanel(0, "808 Drums", drums[0], accent[0], step)
        DrumPanel(1, "909 Drums", drums[1], accent[1], step)
        FxPanel()

        UpdatePanel()

        Panel("Mixer") {
            LabeledSlider("Bass A", Native.getGain(0), 0f, 1f) { Native.setGain(0, it) }
            LabeledSlider("Bass B", Native.getGain(1), 0f, 1f) { Native.setGain(1, it) }
            LabeledSlider("808", Native.getGain(2), 0f, 1f) { Native.setGain(2, it) }
            LabeledSlider("909", Native.getGain(3), 0f, 1f) { Native.setGain(3, it) }
            LabeledSlider("Master", Native.getFx(Fx.MASTER), 0f, 1f) { Native.setFx(Fx.MASTER, it) }
        }
    }
}

@Composable
private fun Panel(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(6.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = Amber, fontSize = 13.sp)
        content()
    }
}

@Composable
private fun LabeledSlider(label: String, initial: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    var v by remember { mutableFloatStateOf(initial) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Txt, fontSize = 12.sp, modifier = Modifier.width(64.dp))
        Slider(value = v, onValueChange = { v = it; onChange(it) }, valueRange = min..max, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StepCell(on: Boolean, playhead: Boolean, selected: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    val color = when {
        on && playhead -> Red
        on -> Amber
        playhead -> Color(0xFF6A4B3A)
        else -> Dim
    }
    Box(
        modifier
            .aspectRatio(0.8f)
            .background(color, RoundedCornerShape(3.dp))
            .border(if (selected) 2.dp else 0.dp, Txt, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { if (label.isNotEmpty()) Text(label, color = Bg, fontSize = 8.sp) }
}

@Composable
private fun BassPanel(b: Int, title: String, steps: MutableList<Int>, playStep: Int) {
    var sel by remember { mutableIntStateOf(0) }
    Panel(title) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (s in 0 until 16) {
                val st = BassStep.unpack(steps[s])
                StepCell(st.gate, playStep == s, sel == s, if (st.gate) noteName(st.note) else "", Modifier.weight(1f)) { sel = s }
            }
        }
        val cur = BassStep.unpack(steps[sel])
        fun put(n: BassStep) { steps[sel] = n.pack(); Native.setBassStep(b, sel, n.pack()) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Schritt ${sel + 1}: ${noteName(cur.note)}", color = Txt, fontSize = 12.sp)
            Button(onClick = { put(cur.copy(gate = !cur.gate)); if (!cur.gate) Native.previewBass(b, cur.note) }) { Text(if (cur.gate) "Gate an" else "Gate aus", fontSize = 11.sp) }
            Button(onClick = { put(cur.copy(accent = !cur.accent)) }) { Text(if (cur.accent) "Acc an" else "Acc aus", fontSize = 11.sp) }
            Button(onClick = { put(cur.copy(slide = !cur.slide)) }) { Text(if (cur.slide) "Sld an" else "Sld aus", fontSize = 11.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { val n = (cur.note - 12).coerceAtLeast(12); put(cur.copy(note = n)); Native.previewBass(b, n) }) { Text("-Okt", fontSize = 11.sp) }
            Button(onClick = { val n = (cur.note - 1).coerceAtLeast(12); put(cur.copy(note = n)); Native.previewBass(b, n) }) { Text("-1", fontSize = 11.sp) }
            Button(onClick = { val n = (cur.note + 1).coerceAtMost(84); put(cur.copy(note = n)); Native.previewBass(b, n) }) { Text("+1", fontSize = 11.sp) }
            Button(onClick = { val n = (cur.note + 12).coerceAtMost(84); put(cur.copy(note = n)); Native.previewBass(b, n) }) { Text("+Okt", fontSize = 11.sp) }
        }
        val names = listOf("Cutoff", "Reso", "EnvMod", "Decay", "Accent", "Wave", "Tune", "Volume")
        for (id in 0 until 8) {
            LabeledSlider(names[id], Native.getBassParam(b, id), 0f, 1f) { Native.setBassParam(b, id, it) }
        }
        Text("Wave: links = Saege, rechts = Rechteck", color = Dim, fontSize = 10.sp)
    }
}

@Composable
private fun DrumPanel(machine: Int, title: String, drums: List<MutableList<Boolean>>, accent: MutableList<Boolean>, playStep: Int) {
    Panel(title) {
        for (v in 0 until 11) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(DRUM_NAMES[v], color = Txt, fontSize = 11.sp, modifier = Modifier.width(26.dp).clickable { Native.previewDrum(machine, v) })
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    for (s in 0 until 16) {
                        StepCell(drums[v][s], playStep == s, false, "", Modifier.weight(1f)) {
                            drums[v][s] = !drums[v][s]
                            Native.setDrumStep(machine, v, s, drums[v][s])
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("AC", color = Txt, fontSize = 11.sp, modifier = Modifier.width(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                for (s in 0 until 16) {
                    StepCell(accent[s], playStep == s, false, "", Modifier.weight(1f)) {
                        accent[s] = !accent[s]
                        Native.setDrumAccent(machine, s, accent[s])
                    }
                }
            }
        }
        Text("Kuerzel antippen = anhoeren", color = Dim, fontSize = 10.sp)
    }
}

@Composable
private fun UpdatePanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Installiert: Build ${Updater.installedBuild(ctx)}") }
    var busy by remember { mutableStateOf(false) }
    Panel("Update") {
        Text(status, color = Txt, fontSize = 12.sp)
        Button(enabled = !busy, onClick = {
            busy = true
            status = "Pruefe ..."
            scope.launch {
                try {
                    val info = withContext(Dispatchers.IO) { Updater.fetchLatest() }
                    val mine = Updater.installedBuild(ctx)
                    if (info.build <= mine) {
                        status = "Aktuell (Build $mine)"
                    } else {
                        status = "Lade Build ${info.build} ..."
                        val f = withContext(Dispatchers.IO) { Updater.download(ctx, info) { p -> status = "Lade Build ${info.build}: $p %" } }
                        status = if (Updater.install(ctx, f)) "Installer geoeffnet (Build ${info.build})"
                        else "Bitte 'Installieren aus dieser Quelle' erlauben, dann nochmal druecken"
                    }
                } catch (e: Exception) {
                    status = "Fehler: ${e.message}"
                }
                busy = false
            }
        }) { Text("Nach Update suchen", fontSize = 12.sp) }
        Text("Netzwerk wird nur bei diesem Knopf genutzt.", color = Dim, fontSize = 10.sp)
    }
}

@Composable
private fun FxToggle(label: String, id: Int) {
    var on by remember { mutableStateOf(Native.getFx(id) > 0.5f) }
    Button(onClick = { on = !on; Native.setFx(id, if (on) 1f else 0f) }) { Text("$label ${if (on) "an" else "aus"}", fontSize = 11.sp) }
}

@Composable
private fun FxPanel() {
    Panel("Effekte") {
        Text("PCF (Filter folgt dem Muster)", color = Amber, fontSize = 11.sp)
        FxToggle("PCF", Fx.PCF_ON)
        LabeledSlider("Freq", Native.getFx(Fx.PCF_FREQ), 0f, 1f) { Native.setFx(Fx.PCF_FREQ, it) }
        LabeledSlider("Reso", Native.getFx(Fx.PCF_RESO), 0f, 1f) { Native.setFx(Fx.PCF_RESO, it) }
        LabeledSlider("Tiefe", Native.getFx(Fx.PCF_DEPTH), 0f, 1f) { Native.setFx(Fx.PCF_DEPTH, it) }
        LabeledSlider("Mix", Native.getFx(Fx.PCF_MIX), 0f, 1f) { Native.setFx(Fx.PCF_MIX, it) }
        Text("Distortion", color = Amber, fontSize = 11.sp)
        FxToggle("Dist", Fx.DIST_ON)
        LabeledSlider("Drive", Native.getFx(Fx.DIST_DRIVE), 0f, 1f) { Native.setFx(Fx.DIST_DRIVE, it) }
        LabeledSlider("Ton", Native.getFx(Fx.DIST_TONE), 0f, 1f) { Native.setFx(Fx.DIST_TONE, it) }
        LabeledSlider("Mix", Native.getFx(Fx.DIST_MIX), 0f, 1f) { Native.setFx(Fx.DIST_MIX, it) }
        Text("Delay (tempo-synchron)", color = Amber, fontSize = 11.sp)
        FxToggle("Delay", Fx.DLY_ON)
        LabeledSlider("Zeit", Native.getFx(Fx.DLY_TIME), 0f, 1f) { Native.setFx(Fx.DLY_TIME, it) }
        LabeledSlider("Feedb.", Native.getFx(Fx.DLY_FB), 0f, 1f) { Native.setFx(Fx.DLY_FB, it) }
        LabeledSlider("Mix", Native.getFx(Fx.DLY_MIX), 0f, 1f) { Native.setFx(Fx.DLY_MIX, it) }
        Text("Kompressor", color = Amber, fontSize = 11.sp)
        FxToggle("Comp", Fx.COMP_ON)
        LabeledSlider("Schwelle", Native.getFx(Fx.COMP_THR), 0f, 1f) { Native.setFx(Fx.COMP_THR, it) }
        LabeledSlider("Ratio", Native.getFx(Fx.COMP_RATIO), 0f, 1f) { Native.setFx(Fx.COMP_RATIO, it) }
        LabeledSlider("Makeup", Native.getFx(Fx.COMP_MAKEUP), 0f, 1f) { Native.setFx(Fx.COMP_MAKEUP, it) }
    }
}
