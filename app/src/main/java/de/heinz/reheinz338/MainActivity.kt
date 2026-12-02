package de.heinz.reheinz338

import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Native.start()
        setContent { ReHeinzApp() }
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
private fun ReHeinzApp() {
    val st = remember {
        Studio().apply {
            bpm = 124f
            songLen = Native.songLen(); loopStart = Native.loopStart(); loopLen = Native.loopLen()
            loopOn = Native.loopOn(); songMode = Native.songMode()
        }
    }
    var showUpdate by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(Unit) {
        while (true) {
            st.step = Native.currentStep()
            for (r in 0 until 4) st.rackStep[r] = Native.currentRackStep(r)
            st.meterL = Native.meter(0)
            st.meterR = Native.meter(1)
            st.gr = Native.gainReduction()
            st.bar = Native.songBar()
            delay(30)
        }
    }

    Box(Modifier.fillMaxSize().background(HW.C.appBackground).safeDrawingPadding()) {
        if (landscape) LandscapeStudio(st, { showUpdate = true }, { showExport = true }) else PortraitStudio(st, { showUpdate = true }, { showExport = true })
    }
    if (showUpdate) UpdateDialog { showUpdate = false }
    if (showExport) ExportDialog(st) { showExport = false }
}

/** Querformat: Transport oben, vier Racks untereinander (scrollbar), FX-Turm rechts (scrollbar). */
@Composable
private fun LandscapeStudio(st: Studio, onUpdate: () -> Unit, onExport: () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        WoodCheek(HW.S.woodWidth)
        Column(Modifier.weight(1f).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Transport(st, false, onUpdate, onExport)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BassRack(st, 0, false)
                    BassRack(st, 1, false)
                    DrumRack(st, 0, false)
                    DrumRack(st, 1, false)
                }
                Column(Modifier.width(HW.S.fxWidth).verticalScroll(rememberScrollState())) { FxTower(st, false) }
            }
        }
        WoodCheek(HW.S.woodWidth)
    }
}

/** Hochformat: feste Transportleiste, darunter Reiter und je ein Rack (wischen oder antippen). */
@Composable
private fun PortraitStudio(st: Studio, onUpdate: () -> Unit, onExport: () -> Unit) {
    val pager = rememberPagerState(pageCount = { 5 })
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Transport(st, true, onUpdate, onExport)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0 until 5) Btn(HW.T.tabs[i], pager.currentPage == i, HW.Transport, Modifier.weight(1f), HW.C.keyActive, 34.dp) { scope.launch { pager.animateScrollToPage(i) } }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (page) {
                    0 -> BassRack(st, 0, true)
                    1 -> BassRack(st, 1, true)
                    2 -> DrumRack(st, 0, true)
                    3 -> DrumRack(st, 1, true)
                    else -> FxTower(st, true)
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, text: String, z: Zone, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Label(label, z.label)
        HRow(2.dp) {
            Btn("-", false, z, Modifier.width(24.dp), h = 24.dp) { onMinus() }
            SevenSeg(text, 20.dp)
            Btn("+", false, z, Modifier.width(24.dp), h = 24.dp) { onPlus() }
        }
    }
}

/** Transportleiste: PLAY/STOP/REW/FF/REC, Tempo, Takt, Loop, Pattern/Song, Shuffle, Update. */
@Composable
private fun Transport(st: Studio, portrait: Boolean, onUpdate: () -> Unit, onExport: () -> Unit) {
    val z = HW.Transport
    val knob = if (portrait) 30.dp else HW.S.knobLandscape
    val h = if (portrait) 34.dp else 28.dp
    fun applyLoop() { Native.setLoop(st.loopOn, st.loopStart, st.loopLen) }
    val buttons: @Composable RowScope.() -> Unit = {
        Btn(HW.T.rew, false, z, Modifier.width(40.dp), h = h) { Native.setBar(0); st.bar = 0 }
        Btn(HW.T.play, st.playing, z, Modifier.width(50.dp), HW.C.playGreen, h) { st.playing = true; Native.setPlaying(true) }
        Btn(HW.T.stop, false, z, Modifier.width(46.dp), h = h) { st.playing = false; Native.setPlaying(false) }
        Btn(HW.T.ff, false, z, Modifier.width(36.dp), h = h) { val n = (st.bar + 1).coerceAtMost(st.songLen - 1); Native.setBar(n); st.bar = n }
        Btn(HW.T.rec, false, z, Modifier.width(42.dp), HW.C.recRed, h) { onExport() }
    }
    val tempo: @Composable RowScope.() -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(HW.T.tempo, z.label)
            SevenSeg("%03d".format(st.bpm.toInt()), 20.dp)
        }
        Knob("", (st.bpm - 60f) / 120f, 0.53f, knob, z) { st.bpm = 60f + it * 120f; Native.setBpm(st.bpm) }
        Knob(HW.T.shuffle, st.shuffle, 0f, knob, z) { st.shuffle = it; Native.setShuffle(it) }
    }
    val song: @Composable RowScope.() -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(HW.T.bar, z.label)
            SevenSeg("%03d".format(st.bar + 1), 20.dp)
        }
        Btn(if (st.songMode) "SONG" else "PTRN", st.songMode, z, Modifier.width(44.dp), HW.C.ledAmber, h) { st.songMode = !st.songMode; Native.setSongMode(st.songMode) }
        Btn(HW.T.setBar, false, z, Modifier.width(36.dp), h = h) { Native.songFromSelection(st.bar); st.bump() }
        Stepper(HW.T.songLen, "%02d".format(st.songLen), z, { st.songLen = (st.songLen - 1).coerceAtLeast(1); Native.setSongLen(st.songLen) }, { st.songLen = (st.songLen + 1).coerceAtMost(64); Native.setSongLen(st.songLen) })
        Btn(HW.T.loop, st.loopOn, z, Modifier.width(44.dp), HW.C.ledAmber, h) { st.loopOn = !st.loopOn; applyLoop() }
        Stepper(HW.T.start, "%02d".format(st.loopStart + 1), z, { st.loopStart = (st.loopStart - 1).coerceAtLeast(0); applyLoop() }, { st.loopStart = (st.loopStart + 1).coerceAtMost(63); applyLoop() })
        Stepper(HW.T.length, "%02d".format(st.loopLen), z, { st.loopLen = (st.loopLen - 1).coerceAtLeast(1); applyLoop() }, { st.loopLen = (st.loopLen + 1).coerceAtMost(64); applyLoop() })
        Btn(HW.T.update, false, z, Modifier.width(40.dp), h = h) { onUpdate() }
    }
    if (portrait) {
        Column(Modifier.fillMaxWidth().zoneBg(z).padding(horizontal = 4.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { buttons() }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                tempo(); song()
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().zoneBg(z).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) { buttons(); tempo(); song() }
    }
}

@Composable
private fun UpdateDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Installiert: Build ${Updater.installedBuild(ctx)}") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Update") },
        text = { Text(status + "\nNetzwerk wird nur bei diesem Knopf genutzt.", fontSize = 13.sp) },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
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
            }) { Text("Nach Update suchen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Schliessen") } }
    )
}

@Composable
private fun ExportDialog(st: Studio, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bars by remember { mutableStateOf(2) }
    var status by remember { mutableStateOf("Nimmt dein Muster ab dem naechsten Taktanfang auf und legt es als WAV in Music/ReHeinz338 ab.") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("WAV-Export") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Takte:", fontSize = 13.sp)
                    for (n in listOf(1, 2, 4)) Btn("$n", bars == n, HW.Transport, Modifier.width(36.dp)) { if (!busy) bars = n }
                }
                Text(status, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                status = "Nehme auf ..."
                scope.launch {
                    try {
                        if (!Native.startRecord(bars)) error("Aufnahme laeuft schon")
                        st.playing = true
                        var waited = 0
                        while (Native.recState() != 3) {
                            delay(100)
                            waited++
                            if (waited > 600) error("Zeitueberschreitung")
                        }
                        val frames = Native.recFrames()
                        val buf = FloatArray(frames * 2)
                        Native.recCopy(buf)
                        val bpm = st.bpm.toInt()
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                        val name = "ReHeinz338_${bpm}bpm_${bars}bar_$stamp.wav"
                        val where = withContext(Dispatchers.IO) { Exporter.save(ctx, name, buf, frames, Native.sampleRate()) }
                        status = "Gespeichert: $where"
                    } catch (e: Exception) {
                        Native.cancelRecord()
                        status = "Fehler: ${e.message}"
                    }
                    busy = false
                }
            }) { Text("Aufnehmen") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Schliessen") } }
    )
}
