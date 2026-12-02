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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
    val st = remember { Studio().apply { bpm = 124f } }
    var showUpdate by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(Unit) {
        while (true) {
            st.step = Native.currentStep()
            st.meterL = Native.meter(0)
            st.meterR = Native.meter(1)
            delay(30)
        }
    }

    Box(Modifier.fillMaxSize().background(Pal.Bg).safeDrawingPadding()) {
        if (landscape) LandscapeStudio(st, { showUpdate = true }, { showExport = true }) else PortraitStudio(st, { showUpdate = true }, { showExport = true })
    }
    if (showUpdate) UpdateDialog { showUpdate = false }
    if (showExport) ExportDialog(st) { showExport = false }
}

@Composable
private fun LandscapeStudio(st: Studio, onUpdate: () -> Unit, onExport: () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        WoodCheek(16.dp)
        Column(Modifier.weight(1f).padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Transport(st, true, onUpdate, onExport)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BassRack(st, 0, true)
                    BassRack(st, 1, true)
                    DrumRack(st, 0, true)
                    DrumRack(st, 1, true)
                }
                Column(Modifier.width(270.dp).verticalScroll(rememberScrollState())) { FxTower(st, true) }
            }
        }
        WoodCheek(16.dp)
    }
}

@Composable
private fun PortraitStudio(st: Studio, onUpdate: () -> Unit, onExport: () -> Unit) {
    val pager = rememberPagerState(pageCount = { 5 })
    val scope = rememberCoroutineScope()
    val tabs = listOf("303 A", "303 B", "808", "909", "FX")
    Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Transport(st, false, onUpdate, onExport)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0 until 5) Btn(tabs[i], pager.currentPage == i, Modifier.weight(1f)) { scope.launch { pager.animateScrollToPage(i) } }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (page) {
                    0 -> BassRack(st, 0, false)
                    1 -> BassRack(st, 1, false)
                    2 -> DrumRack(st, 0, false)
                    3 -> DrumRack(st, 1, false)
                    else -> FxTower(st, false)
                }
            }
        }
    }
}

/** Transportleiste: Play/Stop, Tempo-Anzeige, Tempo und Shuffle. Im Hochformat immer sichtbar. */
@Composable
private fun Transport(st: Studio, compact: Boolean, onUpdate: () -> Unit, onExport: () -> Unit) {
    val knob = if (compact) 30.dp else 40.dp
    Row(
        Modifier.fillMaxWidth().metalPanel().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Btn(if (st.playing) "STOP" else "PLAY", st.playing, Modifier, Pal.Red) {
            st.playing = !st.playing
            Native.setPlaying(st.playing)
        }
        SevenSeg("%03d".format(st.bpm.toInt()), if (compact) 26.dp else 32.dp)
        Label("BPM", Pal.TxtDim, 9)
        Btn("-1", false) { st.bpm = (st.bpm - 1f).coerceIn(60f, 180f); Native.setBpm(st.bpm) }
        Btn("+1", false) { st.bpm = (st.bpm + 1f).coerceIn(60f, 180f); Native.setBpm(st.bpm) }
        Knob("TEMPO", (st.bpm - 60f) / 120f, 0.53f, knob) { st.bpm = 60f + it * 120f; Native.setBpm(st.bpm) }
        Knob("SHUFFLE", st.shuffle, 0f, knob) { st.shuffle = it; Native.setShuffle(it) }
        Box(Modifier.weight(1f))
        Btn("WAV", false) { onExport() }
        Btn("UPD", false) { onUpdate() }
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
                    for (n in listOf(1, 2, 4)) Btn("$n", bars == n) { if (!busy) bars = n }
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
